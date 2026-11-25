#!/usr/bin/env python3
"""Compare the Python wall oracle against Luch wall-only frames at four cameras."""
import shutil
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
    src = (ROOT / "src/probes/probe_walls.luch").read_text()
    failures = 0
    with tempfile.TemporaryDirectory() as td:
        td = Path(td)
        for name, x, y, angle, map_index, deg in CAMERAS:
            text = src.replace("render.init(1056, -3616, 1024, 0)",
                               f"render.init({x}, {y}, {angle}, {map_index})")
            text = text.replace("pub fn run()", "fn main()")
            tmp = ROOT / "src/reftmp"
            shutil.rmtree(tmp, ignore_errors=True)
            tmp.mkdir()
            for dep in (ROOT / "src").glob("*.luch"):
                if dep.name == "main.luch":
                    continue
                (tmp / dep.name).symlink_to(dep)
            program = tmp / "main.luch"
            program.write_text(text)
            subprocess.run([compiler, str(program), "--profile", "qemu", "--llvm-bin", "/usr/bin",
                            "-o", str(td / "walls.bin")], check=True, stdout=subprocess.DEVNULL)
            subprocess.run([sys.executable, str(ROOT.parents[1] / "compiler/runtime/tests/qemu_probe.py"),
                            "--qemu", qemu, "--bin", str(td / "walls.bin"),
                            "--elf", str(td / "walls.elf"), "--state", "2",
                            "--load", f"0x08040000:{assets}",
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
    shutil.rmtree(ROOT / "src/reftmp", ignore_errors=True)
    return 1 if failures else 0


if __name__ == "__main__":
    raise SystemExit(main())
