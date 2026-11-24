#!/usr/bin/env python3
"""Deterministic QEMU check of the doom timing accumulator.

Copies examples/doom/timing.luch into a throwaway directory, compiles a
small main.luch that exercises behind/catch_up/next_last on fixed inputs
(no SysTick, no MMIO - the hardware clock is not modeled in QEMU), and
runs it under the netduinoplus2 board. Any wrong count divides by zero,
which the runtime reports as state 3 / error 1, so state 2 proves every
case passed.

Usage (from the compiler/ directory):
    python3 examples/doom/tools/timing_check.py --qemu /usr/bin/qemu-system-arm
"""

from __future__ import annotations

import argparse
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

MAIN = """import timing;

fn fail() {
    let z: u32 = 0;
    let x: u32 = 1 / z;
}

fn eq(a: u32, b: u32) {
    if a != b { fail(); }
}

fn main() {
    // No time elapsed: nothing is due and last stays put.
    eq(timing.behind(0, 0), 0);
    eq(timing.catch_up(0, 0), 0);
    eq(timing.next_last(0, 0, 0), 0);

    // Sub-tick remainder: 27 ms is not a tick yet.
    eq(timing.behind(27, 0), 0);
    eq(timing.catch_up(27, 0), 0);
    eq(timing.next_last(27, 0, 0), 0);

    // First tick boundary at 28 ms; 1 ms later nothing new is due.
    eq(timing.behind(28, 0), 1);
    eq(timing.catch_up(28, 0), 1);
    eq(timing.next_last(28, 0, 1), 28);
    eq(timing.behind(29, 28), 0);
    eq(timing.catch_up(29, 28), 0);
    eq(timing.next_last(29, 28, 0), 28);

    // Exactly four ticks due, uneven offset: no drop, last advances by 112.
    eq(timing.behind(200, 84), 4);
    eq(timing.catch_up(200, 84), 4);
    eq(timing.next_last(200, 84, 4), 196);

    // Five ticks due: capped at four, the backlog is dropped to now.
    eq(timing.behind(140, 0), 5);
    eq(timing.catch_up(140, 0), 4);
    eq(timing.next_last(140, 0, 4), 140);

    // A long stall: still four ticks, still dropped to now.
    eq(timing.behind(1000, 84), 32);
    eq(timing.catch_up(1000, 84), 4);
    eq(timing.next_last(1000, 84, 4), 1000);

    // u32 wrap across the 49.7-day rollover: 32 ms elapsed, one tick,
    // last + 28 wraps back into range.
    eq(timing.behind(16, 4294967280), 1);
    eq(timing.catch_up(16, 4294967280), 1);
    eq(timing.next_last(16, 4294967280, 1), 12);
}
"""
def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--qemu", required=True, help="qemu-system-arm path")
    parser.add_argument("--llvm-bin", default="/usr/bin", help="LLVM 23.x bin dir")
    parser.add_argument("--jar", default="target/compiler-0.1.0-SNAPSHOT.jar")
    parser.add_argument("--keep", action="store_true", help="keep the temp dir")
    args = parser.parse_args()

    root = Path(__file__).resolve().parents[3]  # compiler/
    work = Path(tempfile.mkdtemp(prefix="luch-timing-"))
    try:
        shutil.copy(root / "examples/doom/timing.luch", work / "timing.luch")
        shutil.copy(root / "examples/doom/stdlib.luch", work / "stdlib.luch")
        (work / "main.luch").write_text(MAIN, encoding="utf-8")

        build = subprocess.run(
            ["java", "-Xmx2g", "-jar", str(root / args.jar),
             str(work / "main.luch"), "--profile", "qemu",
             "--llvm-bin", args.llvm_bin, "-o", str(work / "timing.bin")],
            cwd=root, capture_output=True, text=True)
        if build.returncode != 0:
            sys.stdout.write(build.stdout + build.stderr)
            return 1

        run = subprocess.run(
            [sys.executable, str(root / "runtime/tests/qemu_probe.py"),
             "--qemu", args.qemu, "--bin", str(work / "timing.bin"),
             "--elf", str(work / "timing.elf"), "--state", "2"],
            cwd=root, capture_output=True, text=True)
        sys.stdout.write(run.stdout)
        if run.returncode != 0:
            sys.stdout.write(run.stderr)
            return 1
        return 0
    finally:
        if args.keep:
            print(f"kept {work}")
        else:
            shutil.rmtree(work, ignore_errors=True)


if __name__ == "__main__":
    raise SystemExit(main())
