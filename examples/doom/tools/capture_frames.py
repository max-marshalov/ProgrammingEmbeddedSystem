#!/usr/bin/env python3
"""Capture static 128x64 Doom frames from QEMU as PNG images.

The method is deliberately small and reproducible:

1. compile `src/main.luch` with the `probe_render` feature;
2. write a tape with `(x, y, angle, map, repeat)`;
3. run `qemu_probe.py` with `--state 2` and dump the CCM framebuffer
   (`0x10008000`, 1024 bytes, 128x64, 1 bit per pixel);
4. expand the 1-bit frame to 8-bit grayscale and write a PNG using only the
   Python standard library.

The PNG is a presentation copy. The QEMU dump remains the source of truth.
Generated images go to `examples/doom/captures/`, which is ignored by Git.
"""

from __future__ import annotations

import argparse
import binascii
import struct
import subprocess
import sys
import tempfile
import zlib
from pathlib import Path
from typing import NamedTuple

DOOM = Path(__file__).resolve().parents[1]
REPO = DOOM.parents[1]
DEFAULT_OUT = DOOM / "captures"
FRAME_BASE = 0x10008000
FRAME_BYTES = 128 * 64 // 8
WIDTH = 128
HEIGHT = 64


class Scene(NamedTuple):
    x: int
    y: int
    angle: int
    map_index: int
    repeat: int = 1


class View(NamedTuple):
    style: int = 0
    contrast: int = 0
    brightness: int = 0
    focal: int = 0


# Keep these cameras aligned with tests/test_render.py. The extra exit view
# exercises the E1M1 exit sector without adding a new probe.
SCENES: dict[str, Scene] = {
    "e1m1-spawn": Scene(1056, -3616, 1024, 0),
    "e1m1-room": Scene(2912, -3300, 1024, 0),
    "e1m1-exit": Scene(2912, -4700, 1024, 0),
    "e1m2-spawn": Scene(-32, -240, 1024, 1),
    "e1m2-room": Scene(0, 400, 2048, 1, repeat=2),
}


def frame_pixels(data: bytes) -> list[list[int]]:
    if len(data) != FRAME_BYTES:
        raise ValueError(f"frame is {len(data)} bytes, expected {FRAME_BYTES}")
    pixels: list[list[int]] = []
    for y in range(HEIGHT):
        row = []
        for x in range(WIDTH):
            bit = (data[(y // 8) * WIDTH + x] >> (y % 8)) & 1
            row.append(255 if bit else 0)
        pixels.append(row)
    return pixels


def _chunk(kind: bytes, data: bytes) -> bytes:
    checksum = binascii.crc32(kind + data) & 0xFFFFFFFF
    return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", checksum)


def write_png(path: Path, pixels: list[list[int]], scale: int) -> None:
    if scale < 1:
        raise ValueError("scale must be positive")
    width = WIDTH * scale
    height = HEIGHT * scale
    raw = bytearray()
    for y in range(height):
        raw.append(0)  # PNG filter: none
        source = pixels[y // scale]
        for x in range(width):
            raw.append(source[x // scale])
    header = struct.pack(">IIBBBBB", width, height, 8, 0, 0, 0, 0)
    png = b"\x89PNG\r\n\x1a\n"
    png += _chunk(b"IHDR", header)
    png += _chunk(b"IDAT", zlib.compress(bytes(raw), 9))
    png += _chunk(b"IEND", b"")
    path.write_bytes(png)


def stats(pixels: list[list[int]]) -> tuple[int, tuple[int, int, int, int] | None]:
    xs = [x for row in pixels for x, value in enumerate(row) if value]
    if not xs:
        return 0, None
    ys = [y for y, row in enumerate(pixels) for value in row if value]
    return len(xs), (min(xs), min(ys), max(xs), max(ys))


def build_probe(args: argparse.Namespace, build_dir: Path) -> tuple[Path, Path]:
    binary = build_dir / "render.bin"
    elf = build_dir / "render.elf"
    command = [
        str(args.compiler),
        str(DOOM / "src/main.luch"),
        "--profile", "qemu",
        "--feature", "probe",
        "--feature", "probe_render",
        "--llvm-bin", str(args.llvm_bin),
        "-o", str(binary),
    ]
    subprocess.run(command, check=True)
    if not binary.exists() or not elf.exists():
        raise RuntimeError("compiler did not produce render.bin/render.elf")
    return binary, elf


def run_probe(args: argparse.Namespace, binary: Path, elf: Path,
              build_dir: Path, scene: Scene, frame: Path,
              view: View = View()) -> None:
    tape = build_dir / "frame.tape"
    tape.write_bytes(struct.pack("<iiIIIIiii", scene.x, scene.y, scene.angle,
                                 scene.map_index, scene.repeat, view.style,
                                 view.contrast, view.brightness, view.focal))
    command = [
        sys.executable, str(args.probe),
        "--qemu", str(args.qemu),
        "--bin", str(binary),
        "--elf", str(elf),
        "--state", "2",
        "--load", f"0x08040000:{args.asset}",
        "--load", f"0x10000000:{tape}",
        "--dump", f"0x{FRAME_BASE:x}:{FRAME_BYTES}:{frame}",
    ]
    result = subprocess.run(command, text=True, capture_output=True)
    if result.returncode != 0:
        raise RuntimeError(
            f"QEMU probe failed for {scene}:\n{result.stdout}{result.stderr}"
        )
    if not frame.exists():
        raise RuntimeError(f"QEMU did not write {frame}")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--scene", action="append", choices=list(SCENES),
                        help="scene to capture (repeatable; default: all)")
    parser.add_argument("--out-dir", type=Path, default=DEFAULT_OUT)
    parser.add_argument("--scale", type=int, default=4,
                        help="nearest-neighbour PNG scale (default: 4)")
    parser.add_argument("--style", type=int, default=0,
                        help="renderer style bits (default: 0)")
    parser.add_argument("--contrast", type=int, default=0,
                        help="contrast in 1/16 units; 0 keeps default")
    parser.add_argument("--brightness", type=int, default=0,
                        help="brightness offset (default: 0)")
    parser.add_argument("--focal", type=int, default=0,
                        help="focal length; 0 keeps fixed.FOCAL")
    parser.add_argument("--compiler", type=Path,
                        default=REPO / "compiler/dist/linux/luch/bin/luch")
    parser.add_argument("--llvm-bin", type=Path, default=Path("/usr/bin"))
    parser.add_argument("--qemu", type=Path,
                        default=Path("/usr/bin/qemu-system-arm"))
    parser.add_argument("--asset", type=Path,
                        default=DOOM / "assets/doom_assets.bin")
    parser.add_argument("--probe", type=Path,
                        default=REPO / "compiler/runtime/tests/qemu_probe.py")
    args = parser.parse_args()

    if args.scale < 1:
        parser.error("--scale must be positive")
    if not 0 <= args.style <= 31:
        parser.error("--style must be 0..31")
    if not 0 <= args.contrast <= 64:
        parser.error("--contrast must be 0..64")
    if not -255 <= args.brightness <= 255:
        parser.error("--brightness must be -255..255")
    if args.focal != 0 and not 1 <= args.focal <= 512:
        parser.error("--focal must be 0 or 1..512")

    for label, path in (("compiler", args.compiler), ("asset", args.asset),
                        ("qemu", args.qemu), ("probe", args.probe)):
        if not path.exists():
            raise SystemExit(f"missing {label}: {path}")

    selected = args.scene or list(SCENES)
    args.out_dir.mkdir(parents=True, exist_ok=True)
    view = View(args.style, args.contrast, args.brightness, args.focal)

    with tempfile.TemporaryDirectory(prefix="doom-capture-") as tmp:
        build_dir = Path(tmp)
        binary, elf = build_probe(args, build_dir)
        for name in selected:
            scene = SCENES[name]
            frame = build_dir / f"{name}.frame"
            run_probe(args, binary, elf, build_dir, scene, frame, view)
            pixels = frame_pixels(frame.read_bytes())
            count, bbox = stats(pixels)
            if count == 0:
                raise RuntimeError(f"{name}: QEMU returned an empty frame")
            output = args.out_dir / f"{name}.png"
            write_png(output, pixels, args.scale)
            print(f"{name}: pixels={count} bbox={bbox} -> {output}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
