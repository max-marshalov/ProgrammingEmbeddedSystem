#!/usr/bin/env python3
"""Render the demo run as an animated GIF.

Runs a QEMU build that copies each 4th rendered frame into a static capture
buffer (see the /tmp visualization patch), dumps the buffer via QMP `memsave`
and assembles a GIF. The last captured frame (tick 300) must be byte-identical
to the committed canonical artifact, so the animation shows exactly the
accepted demo.

Usage:
  python3 demo_video.py --qemu /usr/bin/qemu-system-arm \
      --bin target/doom/vis-qemu.bin --elf target/doom/vis-qemu.elf
"""

import argparse
import hashlib
import socket
import subprocess
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[3] / "runtime" / "tests"))
import qemu_probe as qp  # noqa: E402

from PIL import Image  # noqa: E402


FRAME_BYTES = 1024
FRAME_COUNT = 75
CAPTURE_SIZE = FRAME_BYTES * FRAME_COUNT


def launch_and_dump(qemu: Path, binary: Path, elf: Path, capture_addr: int, dump: Path):
    """Run the demo to completion and dump the capture buffer."""
    qp.validate_image(binary, elf)
    state_address = qp.elf_symbol(elf, "luch_program_state")
    with socket.socket() as server:
        server.bind(("127.0.0.1", 0))
        port = server.getsockname()[1]
    args = [str(qemu), "-M", "netduinoplus2", "-display", "none", "-serial", "none",
            "-monitor", "none", "-qmp", f"tcp:127.0.0.1:{port},server=on,wait=off",
            "-device", f"loader,file={binary},addr=0x00000000,force-raw=on",
            "-device", f"loader,file={binary},addr=0x20000000,force-raw=on"]
    process = subprocess.Popen(args, stdout=subprocess.DEVNULL, stderr=subprocess.PIPE)
    try:
        deadline = time.monotonic() + 30
        sock = None
        while time.monotonic() < deadline:
            if process.poll() is not None:
                raise RuntimeError(process.stderr.read().decode(errors="replace"))
            try:
                sock = socket.create_connection(("127.0.0.1", port), timeout=1)
                break
            except OSError:
                time.sleep(0.05)
        if sock is None:
            raise TimeoutError("QEMU monitor did not start")
        with sock, sock.makefile("rb") as stream:
            greeting = qp.read_message(stream)
            if "QMP" not in greeting:
                raise RuntimeError("invalid QMP greeting")
            qp.send(sock, stream, "qmp_capabilities")
            state = 0
            while time.monotonic() < deadline:
                state = qp.read_word(sock, stream, state_address)
                if state == 2:
                    break
                time.sleep(0.05)
            if state != 2:
                raise AssertionError(f"state {state}, expected 2")
            print(f"QEMU state={state}, dumping capture buffer")
            # memsave writes the file on the QEMU side; the HMP parser needs
            # the path quoted, an absolute path keeps it independent of cwd.
            response = qp.send(sock, stream, "human-monitor-command",
                               {"command-line": f'memsave 0x{capture_addr:x} {CAPTURE_SIZE} "{dump}"'})
            if not dump.exists() or dump.stat().st_size != CAPTURE_SIZE:
                raise RuntimeError(f"memsave failed: {response!r}")
            # QEMU may close QMP without replying to quit; require process
            # exit instead, same as qemu_probe.run.
            try:
                sock.sendall(b'{"execute":"quit"}\n')
            except OSError:
                pass
            if process.wait(timeout=5) != 0:
                raise RuntimeError("QEMU did not exit successfully after quit")
    finally:
        if process.poll() is None:
            process.terminate()
        try:
            process.wait(timeout=5)
        except subprocess.TimeoutExpired:
            process.kill()
            process.wait()
    data = dump.read_bytes()
    if len(data) != CAPTURE_SIZE:
        raise AssertionError(f"dump is {len(data)} bytes, expected {CAPTURE_SIZE}")
    return data


def frame_to_pbm(frame: bytes) -> bytes:
    """Frame page layout (bit0=top, 1=lit) to PBM P4 raster (1=black, lit=0)."""
    rows = []
    for y in range(64):
        row = bytearray(16)
        for x in range(128):
            lit = frame[(y >> 3) * 128 + x] & (1 << (y & 7))
            if not lit:
                row[x >> 3] |= 1 << (7 - (x & 7))
        rows.append(row)
    return b"P4\n128 64\n" + b"".join(bytes(r) for r in rows)


def frame_to_image(frame: bytes) -> Image.Image:
    """Frame to a 128x64 image, lit pixels white (OLED look)."""
    img = Image.new("1", (128, 64), 0)
    put = img.load()
    for y in range(64):
        page = frame[(y >> 3) * 128:(y >> 3) * 128 + 128]
        bit = 1 << (y & 7)
        for x in range(128):
            if page[x] & bit:
                put[x, y] = 1
    return img


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--qemu", type=Path, required=True)
    parser.add_argument("--bin", type=Path, required=True)
    parser.add_argument("--elf", type=Path, required=True)
    parser.add_argument("--out-dir", type=Path,
                        default=Path(__file__).resolve().parents[3] / "target" / "doom" / "anim")
    parser.add_argument("--scale", type=int, default=4)
    parser.add_argument("--duration-ms", type=int, default=28)
    args = parser.parse_args()

    capture_addr = qp.elf_symbol(args.elf, "luch.static.CAPTURE")
    args.out_dir.mkdir(parents=True, exist_ok=True)
    data = launch_and_dump(args.qemu, args.bin, args.elf, capture_addr,
                           args.out_dir / "capture.bin")

    frames = [data[i * FRAME_BYTES:(i + 1) * FRAME_BYTES] for i in range(FRAME_COUNT)]

    # The animation must show the accepted demo: the final frame equals the
    # committed canonical artifact byte for byte.
    canonical = (Path(__file__).resolve().parents[1] / "artifacts" / "e1m1-full.pbm").read_bytes()
    final_pbm = frame_to_pbm(frames[-1])
    if final_pbm != canonical:
        raise AssertionError(
            f"final frame differs from artifacts/e1m1-full.pbm: "
            f"capture sha256 {hashlib.sha256(final_pbm).hexdigest()}")
    print(f"final frame == artifacts/e1m1-full.pbm "
          f"(sha256 {hashlib.sha256(canonical).hexdigest()})")

    lit = [sum(bin(b).count('1') for b in f) for f in frames]
    print(f"frames={len(frames)} lit min={min(lit)} max={max(lit)}")
    if min(lit) == 0:
        raise AssertionError("an all-black frame got captured")

    images = [frame_to_image(f).resize((128 * args.scale, 64 * args.scale),
                                       Image.Resampling.NEAREST) for f in frames]
    gif = args.out_dir / "doom.gif"
    images[0].save(gif, save_all=True, append_images=images[1:],
                   duration=args.duration_ms, loop=0, optimize=False)
    images[-1].save(args.out_dir / "doom-final-frame.png")
    (args.out_dir / "capture.bin").unlink()
    print(f"wrote {gif} ({gif.stat().st_size} bytes)")


if __name__ == "__main__":
    sys.exit(main())
