#!/usr/bin/env python3
"""Stream a full QEMU walkthrough frame-by-frame over the gdbstub.

`probe_stream` renders one frame per tick and writes the frame counter to
`0x10008410`. QEMU runs halted (`-S`); gdb sets a hardware watchpoint on that
word, reads the 1024-byte framebuffer at `0x10008000` after each write, and
continues. No multi-frame SRAM buffer is used, so the full 3336-tick
E1M1 -> E1M2 walkthrough fits in one QEMU run.

The raw frames are converted to 8-bit grayscale and encoded with ffmpeg.
Outputs live in `examples/doom/captures/`, which is ignored by Git.
"""

from __future__ import annotations

import argparse
import shutil
import socket
import struct
import subprocess
import sys
import tempfile
import time
from pathlib import Path

DOOM = Path(__file__).resolve().parents[1]
REPO = DOOM.parents[1]
DEFAULT_OUT = DOOM / "captures"
COUNT_ADDRESS = 0x10008410
FRAME_ADDRESS = 0x10008000
FRAME_BYTES = 1024
WIDTH = 128
HEIGHT = 64
DEFAULT_FRAMES = 3336
CLIP_NAME = "full-walkthrough"


def build_probe(args: argparse.Namespace, build_dir: Path) -> tuple[Path, Path]:
    binary = build_dir / "stream.bin"
    elf = build_dir / "stream.elf"
    command = [
        str(args.compiler),
        str(DOOM / "src/main.luch"),
        "--profile", "qemu",
        "--feature", "probe",
        "--feature", "probe_stream",
        "--llvm-bin", str(args.llvm_bin),
        "-o", str(binary),
    ]
    subprocess.run(command, check=True)
    if not binary.exists() or not elf.exists():
        raise RuntimeError("compiler did not produce stream.bin/stream.elf")
    return binary, elf


def free_port() -> int:
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        return sock.getsockname()[1]


def gdb_script(elf: Path, port: int, frames: int, raw: Path) -> str:
    return f"""set pagination off
set confirm off
set can-use-hw-watchpoints 1
file {elf}
target remote 127.0.0.1:{port}
watch *(unsigned int*)0x{COUNT_ADDRESS:x}
python
import gdb
import struct

target = {frames}
last = 0
out = open({str(raw)!r}, "wb")
try:
    while last < target:
        try:
            gdb.execute("continue")
        except gdb.error:
            break
        try:
            word = gdb.selected_inferior().read_memory(0x{COUNT_ADDRESS:x}, 4).tobytes()
        except gdb.error:
            break
        count = struct.unpack("<I", word)[0]
        if count == 0xFFFFFFFF:
            raise RuntimeError("probe_stream reported a failure")
        if count == 0:
            continue
        if count != last + 1:
            raise RuntimeError(f"frame counter jumped from {{last}} to {{count}}")
        frame = gdb.selected_inferior().read_memory(0x{FRAME_ADDRESS:x}, {FRAME_BYTES}).tobytes()
        out.write(frame)
        last = count
finally:
    out.close()
print(f"captured {{last}} frames")
if last != target:
    raise RuntimeError(f"captured {{last}} frames, expected {{target}}")
end
detach
quit
"""


def capture(args: argparse.Namespace, binary: Path, elf: Path,
            build_dir: Path) -> bytes:
    port = free_port()
    qemu_args = [
        str(args.qemu), "-M", "netduinoplus2", "-display", "none",
        "-serial", "none", "-monitor", "none",
        "-gdb", f"tcp:127.0.0.1:{port}", "-S",
        "-device", f"loader,file={binary},addr=0x00000000,force-raw=on",
        "-device", f"loader,file={binary},addr=0x20000000,force-raw=on",
        "-device", f"loader,file={args.asset},addr=0x08040000,force-raw=on",
    ]
    process = subprocess.Popen(qemu_args, stdout=subprocess.DEVNULL,
                               stderr=subprocess.PIPE)
    raw = build_dir / "frames.raw"
    script = build_dir / "capture.gdb"
    script.write_text(gdb_script(elf, port, args.frames, raw))
    try:
        time.sleep(0.5)
        if process.poll() is not None:
            raise RuntimeError(process.stderr.read().decode(errors="replace"))
        result = subprocess.run(
            [args.gdb, "-q", "-batch", "-x", str(script)],
            text=True, capture_output=True, timeout=args.timeout,
        )
        if result.returncode != 0:
            raise RuntimeError(f"gdb failed:\n{result.stdout}{result.stderr}")
        return raw.read_bytes()
    finally:
        if process.poll() is None:
            process.terminate()
        try:
            process.wait(timeout=5)
        except subprocess.TimeoutExpired:
            process.kill()
            process.wait()
        if process.returncode not in (0, -15):
            message = process.stderr.read().decode(errors="replace")
            if message:
                print(message, file=sys.stderr)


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


def write_raw(path: Path, frames: bytes) -> None:
    if len(frames) % FRAME_BYTES:
        raise ValueError("stream length is not a multiple of 1024")
    with path.open("wb") as stream:
        for offset in range(0, len(frames), FRAME_BYTES):
            stream.write(frame_gray(frames[offset:offset + FRAME_BYTES]))


def encode(args: argparse.Namespace, raw: Path, out_dir: Path) -> list[Path]:
    if shutil.which(args.ffmpeg) is None:
        raise RuntimeError(f"ffmpeg not found: {args.ffmpeg}")
    width = WIDTH * args.scale
    height = HEIGHT * args.scale
    base = [
        args.ffmpeg, "-y", "-loglevel", "error",
        "-f", "rawvideo", "-pixel_format", "gray",
        "-video_size", f"{WIDTH}x{HEIGHT}", "-framerate", f"{args.fps:g}",
        "-i", str(raw),
    ]
    outputs: list[Path] = []
    if args.format in ("gif", "both"):
        path = out_dir / f"{CLIP_NAME}.gif"
        subprocess.run(base + [
            "-vf", f"scale={width}:{height}:flags=neighbor,format=gray",
            "-loop", "0", str(path),
        ], check=True)
        outputs.append(path)
    if args.format in ("mp4", "both"):
        path = out_dir / f"{CLIP_NAME}.mp4"
        subprocess.run(base + [
            "-vf", f"scale={width}:{height}:flags=neighbor",
            "-c:v", "libx264", "-pix_fmt", "yuv420p", "-crf", "18",
            "-movflags", "+faststart", str(path),
        ], check=True)
        outputs.append(path)
    return outputs


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--frames", type=int, default=DEFAULT_FRAMES,
                        help=f"frames to capture (default: {DEFAULT_FRAMES})")
    parser.add_argument("--fps", type=float, default=15.0)
    parser.add_argument("--format", choices=("gif", "mp4", "both"),
                        default="mp4")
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
    parser.add_argument("--ffmpeg", default="ffmpeg")
    parser.add_argument("--gdb", default="gdb")
    parser.add_argument("--timeout", type=float, default=900.0)
    args = parser.parse_args()

    if args.frames < 1:
        parser.error("--frames must be positive")
    if args.fps <= 0:
        parser.error("--fps must be positive")
    if args.scale < 1:
        parser.error("--scale must be positive")
    if shutil.which(args.ffmpeg) is None:
        parser.error(f"ffmpeg not found: {args.ffmpeg}")
    for label, path in (("compiler", args.compiler), ("qemu", args.qemu),
                        ("asset", args.asset)):
        if not path.exists():
            raise SystemExit(f"missing {label}: {path}")
    if shutil.which(args.gdb) is None:
        parser.error(f"gdb not found: {args.gdb}")

    args.out_dir.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="doom-stream-") as tmp:
        build_dir = Path(tmp)
        binary, elf = build_probe(args, build_dir)
        raw_bytes = capture(args, binary, elf, build_dir)
        raw = build_dir / "stream.raw"
        write_raw(raw, raw_bytes)
        if args.keep_raw:
            shutil.copyfile(raw, args.out_dir / f"{CLIP_NAME}.raw")
        outputs = encode(args, raw, args.out_dir)
        for output in outputs:
            print(f"{CLIP_NAME}: {args.frames} frames, {args.fps:g} fps -> {output}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
