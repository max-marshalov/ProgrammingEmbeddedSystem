#!/usr/bin/env python3
"""Count executed ARM instructions in recorder PRIMASK intervals on Linux/QEMU TCG.

Run from the checkout after building the compiler JAR:
  python3 research/evidence/2026-12-07-luch-rtos-hook-cost.py --llvm-bin /usr/lib/llvm-23/bin

The single-core deterministic fixture starts with interrupts enabled and has no competing
IRQ source. Its only mask changes are paired @critical entries/exits. A single-instruction
translation block and disabled chaining make each exec record correspond to one guest
instruction. Counts include cpsid i and msr PRIMASK. They are not cycles or physical WCET.
"""

import argparse
from collections import defaultdict
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile


ROOT = Path(__file__).resolve().parents[2]
COMPILER = ROOT / "compiler"
DISASSEMBLED = re.compile(r"^0x([0-9a-f]+):\s+(?:[0-9a-f]{4}\s+){1,2}(\S+)(.*)")
EXECUTED = re.compile(r"^Trace 0: \S+ \[\w+/(\w+)/")


def intervals(log, symbols):
    instructions = {}
    counts = defaultdict(list)
    depth = 0
    step = 0
    with log.open() as trace:
        for line in trace:
            decoded = DISASSEMBLED.match(line)
            if decoded:
                instructions[int(decoded[1], 16)] = (decoded[2].lower(), decoded[3].strip().lower())
                continue
            executed = EXECUTED.match(line)
            if not executed:
                continue
            address = int(executed[1], 16)
            opcode, args = instructions.get(address, ("", ""))
            step += 1
            if opcode == "cpsid" and args == "i":
                if depth == 0:
                    first = step
                    scope = next(name for start, size, name in symbols if start <= address < start + size)
                depth += 1
            elif opcode == "msr" and args.startswith("primask,"):
                if depth < 1:
                    raise ValueError("Unpaired interrupt-mask restore")
                depth -= 1
                if depth == 0:
                    counts[scope].append(step - first + 1)
    if depth or not counts:
        raise ValueError("Missing or incomplete interrupt-mask intervals")
    return counts


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--llvm-bin", type=Path, default=Path("/usr/lib/llvm-23/bin"))
    parser.add_argument("--qemu", default="qemu-system-arm")
    args = parser.parse_args()
    llvm = args.llvm_bin.resolve()
    qemu = shutil.which(args.qemu)
    if qemu is None:
        parser.error(f"Cannot find {args.qemu}")
    subprocess.run([qemu, "--version"], check=True)
    subprocess.run([llvm / "clang", "--version"], check=True)
    with tempfile.TemporaryDirectory() as temporary:
        work = Path(temporary)
        shutil.copyfile(COMPILER / "src/test/resources/rtos-diagnostics/main.luch", work / "main.luch")
        shutil.copyfile(COMPILER / "runtime/rtos_debug.luch", work / "rtos_debug.luch")
        elf = work / "probe.elf"
        subprocess.run(["java", "-jar", COMPILER / "target/compiler-0.1.0-SNAPSHOT.jar",
                        work / "main.luch", "--profile", "qemu", "-g", "--runtime", COMPILER / "runtime",
                        "--llvm-bin", llvm, "-o", elf.with_suffix(".bin")], check=True)
        # luch_debug.py validates the ELF/BIN and manages QMP, GDB and QEMU lifecycle.
        # Interpose only QEMU's TCG tracing options.
        wrapper = work / "qemu-traced"
        help_text = subprocess.check_output([qemu, "-help"], text=True)
        option = "-one-insn-per-tb" if "-one-insn-per-tb" in help_text else "-singlestep"
        wrapper.write_text("#!/bin/sh\nexec \"$HOOK_QEMU\" \"$HOOK_STEP\" -d in_asm,exec,nochain -D \"$HOOK_LOG\" \"$@\"\n")
        wrapper.chmod(0o700)
        log = work / "instructions.log"
        env = dict(os.environ, HOOK_QEMU=qemu, HOOK_STEP=option, HOOK_LOG=str(log))
        batch = work / "stop.gdb"
        batch.write_text("break fixture_frozen\ncontinue\n"
                         "python assert gdb.selected_frame().name() == 'fixture_frozen'\n"
                         "python assert int(gdb.parse_and_eval(\"'rtos_debug.luch'::LUCH_RTOS.frozen\")) == 1\n"
                         "disconnect\n")
        subprocess.run([sys.executable, COMPILER / "tools/luch_debug.py", elf, "--llvm-bin", llvm,
                        "--qemu", wrapper, "--batch", batch], check=True, env=env)
        listing = subprocess.check_output([llvm / "llvm-nm", "--numeric-sort", "--print-size", elf], text=True)
        symbols = []
        for line in listing.splitlines():
            fields = line.split()
            if len(fields) == 4:
                start, size, kind, name = fields
                if kind.lower() == "t":
                    symbols.append((int(start, 16), int(size, 16), name))
                if name.endswith("$LUCH_RTOS"):
                    print(f"Root size: {int(size, 16)} bytes")
        count = intervals(log, symbols)
        for scope, values in sorted(count.items()):
            print(f"{scope}: calls={len(values)}, min={min(values)}, max={max(values)}")
        subprocess.run([llvm / "llvm-size", elf], check=True)


if __name__ == "__main__":
    main()
