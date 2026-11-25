#!/usr/bin/env python3
"""Compare the Python wall oracle against Luch wall-only frames at four cameras."""
import struct
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "tools"))
import render_reference  # noqa: E402

CAMERAS = [
    ("E1M1 spawn", 1056, -3616, 1024, 0, 90),
    ("E1M1 room", 2912, -3300, 1024, 0, 90),
    ("E1M2 spawn", -32, -240, 1024, 1, 90),
    ("E1M2 room", 0, 400, 2048, 1, 180),
]


def frame_bits(r) -> bytearray:
    out = bytearray(1024)
    for y in range(64):
        for x in range(128):
            if r.frame[y][x]:
                out[(y // 8) * 128 + x] |= 1 << (y % 8)
    return out


def main() -> int:
    compiler, qemu = sys.argv[1], sys.argv[2]
    assets = ROOT / "assets" / "doom_assets.bin"
    failures = 0
    with tempfile.TemporaryDirectory() as td:
        td = Path(td)
        subprocess.run([compiler, str(ROOT / "src" / "main.luch"), "--profile", "qemu",
                        "--feature", "probe", "--feature", "probe_walls",
                        "--llvm-bin", "/usr/bin", "-o", str(td / "walls.bin")],
                       check=True, stdout=subprocess.DEVNULL)
        for name, x, y, angle, map_index, deg in CAMERAS:
            tape = td / "tape.bin"
            tape.write_bytes(struct.pack("<4i", x, y, angle, map_index))
            subprocess.run([sys.executable, str(ROOT.parents[1] / "compiler/runtime/tests/qemu_probe.py"),
                            "--qemu", qemu, "--bin", str(td / "walls.bin"),
                            "--elf", str(td / "walls.elf"), "--state", "2",
                            "--load", f"0x08040000:{assets}",
                            "--load", f"0x10000000:{tape}",
                            "--dump", f"0x10008000:1024:{td / 'frame.bin'}"],
                           check=True, stdout=subprocess.DEVNULL)
            a = render_reference.Asset()
            r = render_reference.Renderer(a, map_index, x, y, deg)
            r.render()
            ref = frame_bits(r)
            got = (td / "frame.bin").read_bytes()
            diff = sum((got[i] ^ ref[i]).bit_count() for i in range(1024))
            ok = diff <= 82  # 1% of 8192 pixels
            print(f"{'ok ' if ok else 'FAIL'} {name}: diff={diff} bits ({diff/8192:.3%})")
            failures += 0 if ok else 1
    return 1 if failures else 0


if __name__ == "__main__":
    raise SystemExit(main())
