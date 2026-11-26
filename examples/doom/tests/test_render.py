#!/usr/bin/env python3
"""Pixel-exact QEMU regression test for four deterministic Doom views.

The framebuffer is deterministic. An intentional renderer change must update
the expected SHA-256 values along with the visual bounds.
"""

from __future__ import annotations

import argparse
import hashlib
import struct
import subprocess
import sys
import tempfile
from pathlib import Path

# name, x, y, angle, map, pixel range, sprite range
CAMERAS = [
    ("E1M1 spawn", 1056, -3616, 1024, 0, (3300, 3450), (18, 22)),
    ("E1M1 room", 2912, -3300, 1024, 0, (2100, 2250), (55, 65)),
    ("E1M2 spawn", -32, -240, 1024, 1, (3300, 3450), (75, 85)),
    ("E1M2 room", 0, 400, 2048, 1, (1300, 1420), (0, 0)),
]

EXPECTED_FRAME_SHA256 = {
    "E1M1 spawn": "a96a023ae4ab33ef5829e4e74fa4ea83e23aaa1e7750ac3f2796e37f991efab4",
    "E1M1 room": "3fc5e3a5078b8d29a1312e66f78755d36c09fe9ba863879d8beed6357f715c3a",
    "E1M2 spawn": "73505a80978e28a5138e957ae360f5b62adbe79e13b4d203394c314cc6495263",
    "E1M2 room": "634d341c02877fa530ba6d92ac6adcfa4158108ea9dedba7e726893f3ba2e88b",
}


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
            tape.write_bytes(struct.pack("<iiIIIIiii", x, y, angle, map_index,
                                         repeat, 0, 0, 0, 0))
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
            frame_sha256 = hashlib.sha256(frame.read_bytes()).hexdigest()
            sprites = struct.unpack("<I", (tmpdir / "sprites.bin").read_bytes())[0]
            any_sprites += sprites
            ok = (low <= count <= high and x1 > x0 and y1 > y0
                  and spr_low <= sprites <= spr_high
                  and frame_sha256 == EXPECTED_FRAME_SHA256[name])
            print(f"{'ok  ' if ok else 'FAIL'} {name}: pixels={count} bbox=({x0},{y0})-({x1},{y1}) sprites={sprites} repeat={repeat} sha256={frame_sha256[:16]}")
            if not ok:
                failures += 1
    if any_sprites == 0:
        print("FAIL: no sprite pixels in any camera")
        failures += 1
    return 1 if failures else 0


if __name__ == "__main__":
    raise SystemExit(main())
