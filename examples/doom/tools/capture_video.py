#!/usr/bin/env python3
"""Record a short QEMU clip and encode it as GIF and/or MP4.

`probe_video` renders up to 12 frames into SRAM at 0x2001C000. One QEMU run
produces the whole clip; the host dumps the buffer after state 2, converts
each 1024-byte 1-bit frame to 8-bit grayscale, and lets ffmpeg scale it with
nearest-neighbour.

The raw QEMU frames are the source of truth; GIF/MP4 are presentation copies.
Outputs go to `examples/doom/captures/`, which is ignored by Git.
"""

from __future__ import annotations

import argparse
import shutil
import struct
import subprocess
import sys
import tempfile
from pathlib import Path
from typing import NamedTuple

DOOM = Path(__file__).resolve().parents[1]
REPO = DOOM.parents[1]
DEFAULT_OUT = DOOM / "captures"
COUNT_ADDRESS = 0x10008410
VIDEO_BASE = 0x2001C000
MAX_FRAMES = 12
FRAME_BYTES = 1024
WIDTH = 128
HEIGHT = 64


class Scene(NamedTuple):
    map_index: int
    start_tick: int


# Start ticks are calibrated against the deterministic autopilot route.
# `e1m1-exit` and the E1M2 segments intentionally start shortly before the
# interesting state; the probe fails if a segment runs past the route.
SCENES: dict[str, Scene] = {
    "e1m1-spawn": Scene(0, 0),
    "e1m1-exit": Scene(0, 600),
    "e1m2-key": Scene(1, 600),
    "e1m2-exit": Scene(1, 1600),
}


def frame_gray(data: bytes) -> bytes:
    if len(data) != FRAME_BYTES:
        raise ValueError(f"frame is {len(data)} bytes, expected {FRAME_BYTES}")
    out = bytearray(WIDTH * HEIGHT)
    index = 0
    for y in range(HEIGHT):
        for x in range(WIDTH):
            bit = (data[(y // 8) * WIDTH + x] >> (y % 8)) & 1
            out[index] = 255 if bit else 0
            index += 1
    return bytes(out)


def build_probe(args: argparse.Namespace, build_dir: Path) -> tuple[Path, Path]:
    binary = build_dir / "video.bin"
    elf = build_dir / "video.elf"
    command = [
        str(args.compiler),
        str(DOOM / "src/main.luch"),
        "--profile", "qemu",
        "--feature", "probe",
        "--feature", "probe_video",
        "--llvm-bin", str(args.llvm_bin),
        "-o", str(binary),
    ]
    subprocess.run(command, check=True)
    if not binary.exists() or not elf.exists():
        raise RuntimeError("compiler did not produce video.bin/video.elf")
    return binary, elf


def dump_frames(args: argparse.Namespace, binary: Path, elf: Path,
                build_dir: Path, scene: Scene, frames: int,
                stride: int) -> bytes:
    tape = build_dir / "video.tape"
    count_file = build_dir / "count.bin"
    frames_file = build_dir / "frames.bin"
    tape.write_bytes(struct.pack("<IIII", scene.map_index, scene.start_tick,
                                 frames, stride))
    command = [
        sys.executable, str(args.probe),
        "--qemu", str(args.qemu),
        "--bin", str(binary),
        "--elf", str(elf),
        "--state", "2",
        "--timeout", "300",
        "--load", f"0x08040000:{args.asset}",
        "--load", f"0x10000000:{tape}",
        "--dump", f"0x{COUNT_ADDRESS:x}:4:{count_file}",
        "--dump", f"0x{VIDEO_BASE:x}:{MAX_FRAMES * FRAME_BYTES}:{frames_file}",
    ]
    result = subprocess.run(command, text=True, capture_output=True)
    if result.returncode != 0:
        raise RuntimeError(f"QEMU probe failed:\n{result.stdout}{result.stderr}")
    count = struct.unpack("<I", count_file.read_bytes())[0]
    if count != frames:
        raise RuntimeError(f"QEMU recorded {count} frames, expected {frames}")
    raw = frames_file.read_bytes()
    if len(raw) < frames * FRAME_BYTES:
        raise RuntimeError(f"frame dump is {len(raw)} bytes, expected at least "
                           f"{frames * FRAME_BYTES}")
    return raw[:frames * FRAME_BYTES]


def write_raw(path: Path, frames: bytes) -> None:
    with path.open("wb") as stream:
        for offset in range(0, len(frames), FRAME_BYTES):
            stream.write(frame_gray(frames[offset:offset + FRAME_BYTES]))


def encode(args: argparse.Namespace, raw: Path, out_dir: Path, name: str,
           fps: float) -> list[Path]:
    if shutil.which(args.ffmpeg) is None:
        raise RuntimeError(f"ffmpeg not found: {args.ffmpeg}")
    width = WIDTH * args.scale
    height = HEIGHT * args.scale
    base = [
        args.ffmpeg, "-y", "-loglevel", "error",
        "-f", "rawvideo", "-pixel_format", "gray",
        "-video_size", f"{WIDTH}x{HEIGHT}", "-framerate", f"{fps:g}",
        "-i", str(raw),
    ]
    outputs: list[Path] = []
    if args.format in ("gif", "both"):
        path = out_dir / f"{name}.gif"
        command = base + [
            "-vf", f"scale={width}:{height}:flags=neighbor,format=gray",
            "-loop", "0", str(path),
        ]
        subprocess.run(command, check=True)
        outputs.append(path)
    if args.format in ("mp4", "both"):
        path = out_dir / f"{name}.mp4"
        command = base + [
            "-vf", f"scale={width}:{height}:flags=neighbor",
            "-c:v", "libx264", "-pix_fmt", "yuv420p", "-crf", "18",
            "-movflags", "+faststart", str(path),
        ]
        subprocess.run(command, check=True)
        outputs.append(path)
    return outputs


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--scene", action="append", choices=list(SCENES),
                        help="scene to record (repeatable; default: all)")
    parser.add_argument("--start-tick", type=int,
                        help="override the scene start tick")
    parser.add_argument("--frames", type=int, default=MAX_FRAMES,
                        help=f"number of frames (1..{MAX_FRAMES})")
    parser.add_argument("--stride", type=int, default=1,
                        help="ticks between captured frames")
    parser.add_argument("--fps", type=float, default=15.0,
                        help="output fps before stride (default: 15)")
    parser.add_argument("--format", choices=("gif", "mp4", "both"),
                        default="both")
    parser.add_argument("--scale", type=int, default=4)
    parser.add_argument("--out-dir", type=Path, default=DEFAULT_OUT)
    parser.add_argument("--keep-raw", action="store_true")
    parser.add_argument("--compiler", type=Path,
                        default=REPO / "compiler/dist/linux/luch/bin/luch")
    parser.add_argument("--llvm-bin", type=Path, default=Path("/usr/bin"))
    parser.add_argument("--qemu", type=Path,
                        default=Path("/usr/bin/qemu-system-arm"))
    parser.add_argument("--asset", type=Path,
                        default=DOOM / "assets/doom_assets.bin")
    parser.add_argument("--probe", type=Path,
                        default=REPO / "compiler/runtime/tests/qemu_probe.py")
    parser.add_argument("--ffmpeg", default="ffmpeg")
    args = parser.parse_args()

    if not 1 <= args.frames <= MAX_FRAMES:
        parser.error(f"--frames must be 1..{MAX_FRAMES}")
    if args.start_tick is not None and args.start_tick < 0:
        parser.error("--start-tick must be non-negative")
    if args.stride < 1:
        parser.error("--stride must be positive")
    if args.fps <= 0:
        parser.error("--fps must be positive")
    if args.scale < 1:
        parser.error("--scale must be positive")
    if shutil.which(args.ffmpeg) is None:
        parser.error(f"ffmpeg not found: {args.ffmpeg}")
    for label, path in (("compiler", args.compiler), ("asset", args.asset),
                        ("qemu", args.qemu), ("probe", args.probe)):
        if not path.exists():
            raise SystemExit(f"missing {label}: {path}")

    selected = args.scene or list(SCENES)
    args.out_dir.mkdir(parents=True, exist_ok=True)
    fps = args.fps / args.stride

    with tempfile.TemporaryDirectory(prefix="doom-video-") as tmp:
        build_dir = Path(tmp)
        binary, elf = build_probe(args, build_dir)
        for name in selected:
            scene = SCENES[name]
            if args.start_tick is not None:
                scene = Scene(scene.map_index, args.start_tick)
            frames = dump_frames(args, binary, elf, build_dir, scene,
                                 args.frames, args.stride)
            raw = build_dir / f"{name}.raw"
            write_raw(raw, frames)
            if args.keep_raw:
                shutil.copyfile(raw, args.out_dir / f"{name}.raw")
            outputs = encode(args, raw, args.out_dir, name, fps)
            for output in outputs:
                print(f"{name}: {args.frames} frames, {fps:g} fps -> {output}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
