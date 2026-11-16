#!/usr/bin/env python3
"""Compile every checked-in Luch example and observe standalone programs in QEMU.

Run from compiler/: python3 tools/qemu_examples.py. Hardware observations are
not peripheral tests: QEMU's F405 model is not the physical F427 board.
"""
import importlib.util
import os
import shutil
import socket
import subprocess
import sys
import tempfile
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.dont_write_bytecode = True
JAR = ROOT / "target/compiler-0.1.0-SNAPSHOT.jar"
LLVM = os.environ.get("LUCH_LLVM_BIN", "/usr/lib/llvm-23/bin")
QEMU = os.environ.get("LUCH_QEMU", "/usr/bin/qemu-system-arm")
spec = importlib.util.spec_from_file_location("qemu_probe", ROOT / "runtime/tests/qemu_probe.py")
probe = importlib.util.module_from_spec(spec)
spec.loader.exec_module(probe)

VALUES = {"control": 8, "aggregates": 30, "modules": 12}
ERRORS = {"borrow": "BORROW_CONFLICT", "bounds": "INDEX_OUT_OF_BOUNDS",
          "dangling": "DANGLING_REFERENCE", "moved": "USE_AFTER_MOVE"}
CONTROL_ERRORS = {"trap": 20, "trap-critical": 20, "unreachable": 21, "unreachable-critical": 21}


def invoke(*args):
    return subprocess.run(args, cwd=ROOT, text=True, capture_output=True, timeout=60)


def wait_for_terminal(connection, stream, state_addr, deadline):
    state = 0
    while time.monotonic() < deadline:
        state = probe.read_word(connection, stream, state_addr)
        # Runtime записывает 3 до BKPT, затем QEMU без отладчика входит в HardFault (4).
        if state in (2, 4):
            break
        time.sleep(0.05)
    return state


def observe(binary, elf):
    probe.validate_image(binary, elf)
    state_addr = probe.elf_symbol(elf, "luch_program_state")
    def optional_symbol(name):
        try:
            return probe.elf_symbol(elf, name)
        except ValueError as exc:
            if str(exc).startswith("symbol "):
                return None
            raise
    error_addr = optional_symbol("luch_error_code")
    fault_addr = optional_symbol("luch_fault_status")
    with socket.socket() as reserve:
        reserve.bind(("127.0.0.1", 0))
        port = reserve.getsockname()[1]
    command = [QEMU, "-M", "netduinoplus2", "-display", "none", "-serial", "none",
               "-monitor", "none", "-qmp", f"tcp:127.0.0.1:{port},server=on,wait=off",
               "-device", f"loader,file={binary},addr=0x00000000,force-raw=on",
               "-device", f"loader,file={binary},addr=0x20000000,force-raw=on"]
    process = subprocess.Popen(command, stdout=subprocess.DEVNULL, stderr=subprocess.PIPE)
    try:
        deadline = time.monotonic() + 4
        while True:
            if process.poll() is not None:
                raise RuntimeError(process.stderr.read().decode(errors="replace"))
            try:
                connection = socket.create_connection(("127.0.0.1", port), timeout=1)
                break
            except OSError:
                if time.monotonic() >= deadline:
                    raise TimeoutError("QMP not available")
                time.sleep(0.05)
        with connection, connection.makefile("rb") as stream:
            if "QMP" not in probe.read_message(stream):
                raise RuntimeError("invalid QMP greeting")
            probe.send(connection, stream, "qmp_capabilities")
            state = wait_for_terminal(connection, stream, state_addr, deadline)
            error = probe.read_word(connection, stream, error_addr) if error_addr is not None else None
            fault = probe.read_word(connection, stream, fault_addr) if fault_addr is not None else None
            connection.sendall(b'{"execute":"quit"}\n')
            if process.wait(timeout=5) != 0:
                raise RuntimeError("QEMU did not exit successfully")
            return state, error, fault
    finally:
        if process.poll() is None:
            process.terminate()
            try:
                process.wait(timeout=5)
            except subprocess.TimeoutExpired:
                process.kill()
                process.wait()


def main():
    if len(sys.argv) > 2 or (len(sys.argv) == 2 and sys.argv[1] != "--controls-only"):
        raise SystemExit("Usage: qemu_examples.py [--controls-only]")
    controls_only = len(sys.argv) == 2
    all_files = set((ROOT / "examples").rglob("*.luch"))
    standalone = sorted(p for p in all_files if p.name == "main.luch")
    support = {p for p in all_files if p.name == "stdlib.luch"}
    support.add(ROOT / "examples/language/modules/math/values.luch")
    invalid = {ROOT / "examples/language/invalid" / (name + ".luch") for name in ERRORS}
    unknown = all_files - set(standalone) - support - invalid
    if unknown:
        raise RuntimeError(f"unclassified Luch source files: {sorted(map(str, unknown))}")
    if controls_only:
        standalone = [p for p in standalone if "control-builtins" in p.parts]
        support = {p for p in support if "control-builtins" in p.parts}
        invalid = set()
    failures = 0
    with tempfile.TemporaryDirectory(prefix="luch-examples-") as directory:
        temp = Path(directory)
        for source in standalone:
            relative = source.relative_to(ROOT)
            hardware = "hardware-tests" in source.parts or source.parent.name == "led"
            target_source = source
            if source.parent.name in VALUES and source.parent.parent.name == "language":
                copy = temp / source.parent.name
                shutil.copytree(source.parent, copy)
                target_source = copy / "main.luch"
                value = VALUES[source.parent.name]
                with target_source.open("a", encoding="utf-8") as output:
                    output.write(f"\nfn main() {{ if result() != {value} {{ let z: i32 = 0; let fail: i32 = 1 / z; }} }}\n")
            binary = temp / (str(relative).replace("/", "_") + ".bin")
            built = invoke("java", "-jar", str(JAR), str(target_source), "--profile", "qemu",
                           "--llvm-bin", LLVM, "-o", str(binary))
            if built.returncode:
                print(f"FAIL {relative}: build: {built.stderr.strip()}", flush=True)
                failures += 1
                continue
            try:
                state, error, fault = observe(binary, binary.with_suffix(".elf"))
            except (OSError, RuntimeError, TimeoutError, subprocess.TimeoutExpired) as exc:
                print(f"FAIL {relative}: QEMU: {exc}", flush=True)
                failures += 1
                continue
            fault_text = f"0x{fault:08x}" if fault is not None else "n/a"
            expected = CONTROL_ERRORS.get(source.parent.name) if source.parent.parent.name == "control-builtins" else None
            failed = (state != 4 or error != expected) if expected is not None else (
                state not in (1, 2) if hardware else (state != 2 or error not in (0, None)))
            kind = 'FAIL' if failed else ('HARDWARE_UNVERIFIED' if hardware else ('EXPECTED_ERROR' if expected is not None else 'PROGRAM'))
            print(f"{kind} {relative}: state={state} error={error} fault={fault_text}", flush=True)
            failures += failed
        for source in sorted(invalid):
            code = ERRORS[source.stem]
            result = invoke("java", "-jar", str(JAR), str(source), "-o", str(temp / (source.stem + ".ll")))
            ok = result.returncode != 0 and code in result.stderr
            print(f"{'EXPECTED_ERROR' if ok else 'FAIL'} {source.relative_to(ROOT)}: {code}", flush=True)
            failures += not ok
        for source in sorted(support):
            print(f"MODULE {source.relative_to(ROOT)}: used by an importing program", flush=True)
    print(f"TOTAL standalone={len(standalone)} negative={len(invalid)} modules={len(support)} failures={failures}; hardware outcomes are unverified")
    return int(bool(failures))


if __name__ == "__main__":
    sys.exit(main())
