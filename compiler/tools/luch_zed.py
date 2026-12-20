#!/usr/bin/env python3
"""Build a Luch debug image and serve the Zed GDB profile over TCP."""

import argparse
import os
from pathlib import Path
import shutil
import signal
import subprocess
import sys
import tempfile

import luch_debug


COMPILER = Path(__file__).resolve().parents[1]
DEMO = COMPILER / "src/test/resources/debugger/main.luch"
SYMBOLS = COMPILER.parent / ".zed/build/tcp/firmware.elf"
PORT = 3335
BUILD_TIMEOUT_SECONDS = 300


def compiler_command():
    if configured := os.environ.get("LUCH_BIN"):
        return [luch_debug.tool(configured)]
    package = (COMPILER / "dist/windows/luch/luch.exe" if os.name == "nt"
               else COMPILER / "dist/linux/luch/bin/luch")
    if package.is_file():
        return [str(package)]
    if installed := shutil.which("luch"):
        return [installed]
    jar = COMPILER / "target/compiler-0.1.0-SNAPSHOT.jar"
    if jar.is_file():
        return [luch_debug.tool("java"), "-jar", str(jar)]
    raise ValueError("Build the Luch compiler or set LUCH_BIN to its executable")


def serve(source):
    source = source.resolve(strict=True)
    if source.name != "main.luch" or not source.is_file():
        raise ValueError("Open the program's main.luch before starting its debug server")

    qemu = luch_debug.tool(os.environ.get("LUCH_QEMU", "qemu-system-arm"))
    llvm = os.environ.get("LUCH_LLVM_BIN")
    objcopy = luch_debug.tool(Path(llvm) / "llvm-objcopy" if llvm else "llvm-objcopy")

    SYMBOLS.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="luch-debug-", dir=SYMBOLS.parent) as temporary:
        work = Path(temporary)
        binary = work / "program.bin"
        elf = binary.with_suffix(".elf")
        command = compiler_command() + [str(source), "--profile", "qemu", "-g",
                                        "--runtime", str(COMPILER / "runtime"),
                                        "-o", str(binary)]
        if llvm:
            command.extend(["--llvm-bin", llvm])
        try:
            subprocess.run(command, check=True, timeout=BUILD_TIMEOUT_SECONDS)
        except subprocess.TimeoutExpired as error:
            raise RuntimeError(f"Luch firmware build exceeded {BUILD_TIMEOUT_SECONDS} seconds") from error

        snapshot = luch_debug.prepare_image(elf, binary, work, objcopy)
        with luch_debug.emulator(qemu, work, PORT) as (process, port):
            # Only the process that obtained the port can publish session symbols.
            os.replace(snapshot, SYMBOLS)
            print(f"GDB server: {luch_debug.HOST}:{port}\nELF: {SYMBOLS}", flush=True)
            print("Start 'Luch: attach to QEMU (TCP)' in Zed. Ctrl+C stops QEMU.", flush=True)
            return process.wait()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", nargs="?", type=Path, default=DEMO)
    args = parser.parse_args()
    return serve(args.source)


def stop(signum, _frame):
    raise SystemExit(128 + signum)


if __name__ == "__main__":
    signal.signal(signal.SIGTERM, stop)
    if hasattr(signal, "SIGBREAK"):
        signal.signal(signal.SIGBREAK, stop)
    try:
        sys.exit(main())
    except KeyboardInterrupt:
        sys.exit(130)
    except (OSError, ValueError, RuntimeError, subprocess.SubprocessError) as error:
        sys.exit(f"luch-zed: {error}")
