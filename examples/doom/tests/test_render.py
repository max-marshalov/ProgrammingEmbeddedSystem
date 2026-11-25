#!/usr/bin/env python3
"""QEMU visual smoke test for the Doom renderer.

Runs four cameras, dumps the 128x64 1-bit CCM frame, and checks that each
view produces a plausible non-empty image. This is a regression guard, not a
pixel-exact reference: the renderer is deterministic, so a future intentional
renderer change should update the expected bounds here.
"""

from __future__ import annotations

import argparse
import struct
import subprocess
import sys
import tempfile
from pathlib import Path

# name, x, y, angle, map, pixel range, sprite range
CAMERAS = [
    ("E1M1 spawn", 1056, -3616, 1024, 0, (3850, 4000), (12, 16)),
    ("E1M1 room", 2912, -3300, 1024, 0, (1950, 2050), (38, 46)),
    ("E1M2 spawn", -32, -240, 1024, 1, (3860, 4010), (67, 75)),
    ("E1M2 room", 0, 400, 2048, 1, (1530, 1590), (0, 0)),
]


def frame_stats(path: Path) -> tuple[int, int, int, int, int]:
    data = path.read_bytes()
    if len(data) != 1024:
        raise AssertionError(f"frame is {len(data)} bytes, expected 1024")
    xs: list[int] = []
    ys: list[int] = []
    for y in range(64):
        for x in range(128):
            if (data[(y // 8) * 128 + x] >> (y % 8)) & 1:
                xs.append(x)
                ys.append(y)
    if not xs:
        return 0, 0, 0, 0, 0
    return len(xs), min(xs), min(ys), max(xs), max(ys)


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--probe", required=True, type=Path)
    ap.add_argument("--qemu", default="/usr/bin/qemu-system-arm")
    ap.add_argument("--bin", required=True, type=Path)
    ap.add_argument("--elf", required=True, type=Path)
    ap.add_argument("--asset", required=True, type=Path)
    args = ap.parse_args()

    failures = 0
    any_sprites = 0
    with tempfile.TemporaryDirectory(prefix="doom-render-") as tmp:
        tmpdir = Path(tmp)
        for name, x, y, angle, map_index, (low, high), (spr_low, spr_high) in CAMERAS:
            tape = tmpdir / "tape.bin"
            frame = tmpdir / "frame.bin"
            repeat = 2 if name == "E1M2 room" else 1
            tape.write_bytes(struct.pack("<iiIII", x, y, angle, map_index, repeat))
            cmd = [
                sys.executable,
                str(args.probe),
                "--qemu", args.qemu,
                "--bin", str(args.bin),
                "--elf", str(args.elf),
                "--state", "2",
                "--load", f"0x08040000:{args.asset}",
                "--load", f"0x10000000:{tape}",
                "--dump", f"0x10008000:1024:{frame}",
                "--dump", "0x1000840C:4:" + str(tmpdir / "sprites.bin"),
            ]
            result = subprocess.run(cmd, text=True, capture_output=True)
            if result.returncode != 0:
                print(f"FAIL {name}: probe rc={result.returncode}\n{result.stdout}{result.stderr}")
                failures += 1
                continue
            count, x0, y0, x1, y1 = frame_stats(frame)
            sprites = struct.unpack("<I", (tmpdir / "sprites.bin").read_bytes())[0]
            any_sprites += sprites
            ok = low <= count <= high and x1 > x0 and y1 > y0 and spr_low <= sprites <= spr_high
            print(f"{'ok  ' if ok else 'FAIL'} {name}: pixels={count} bbox=({x0},{y0})-({x1},{y1}) sprites={sprites} repeat={repeat}")
            if not ok:
                failures += 1
    if any_sprites == 0:
        print("FAIL: no sprite pixels in any camera")
        failures += 1
    return 1 if failures else 0


if __name__ == "__main__":
    raise SystemExit(main())
