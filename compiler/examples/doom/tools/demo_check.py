#!/usr/bin/env python3
"""Run the Doom demo in QEMU and capture the observable frame.

The firmware must reach luch_program_state = 2 on its own; the script only
reads memory through the QMP monitor. PBM (P4) is the artifact of record and
the PNG is the human view of the same bytes.
"""

import argparse
import hashlib
import re
import socket
import struct
import subprocess
import sys
import time
import zlib
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[3] / "runtime" / "tests"))
from qemu_probe import elf_symbol, read_message, send, validate_image  # noqa: E402

FRAME = "luch.static.doom_frame"
TICK = "luch.static.doom_tick"
STATUS = "luch.static.doom_demo_status"


def read_words(sock, stream, address, count):
    command = f"xp /{count}wx 0x{address:x}"
    reply = send(sock, stream, "human-monitor-command", {"command-line": command})
    words = [int(value, 16) for value in re.findall(r"0x([0-9a-fA-F]{8})", reply)]
    if len(words) != count:
        raise RuntimeError(f"expected {count} words from {command!r}, got {len(words)}")
    return words


def lit_count(frame):
    return sum(bin(byte).count("1") for byte in frame)


def pbm(frame):
    rows = []
    for y in range(64):
        row = bytearray(16)
        for x in range(128):
            if not (frame[(y >> 3) * 128 + x] >> (y & 7)) & 1:
                row[x >> 3] |= 0x80 >> (x & 7)  # PBM: 1 is black, frame bit is lit.
        rows.append(bytes(row))
    return b"P4\n128 64\n" + b"".join(rows)


def png(frame):
    raw = bytearray()
    for y in range(64):
        raw.append(0)
        for x in range(128):
            raw.append(255 if (frame[(y >> 3) * 128 + x] >> (y & 7)) & 1 else 0)
    def chunk(kind, data):
        body = kind + data
        return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body))
    header = struct.pack(">IIBBBBB", 128, 64, 8, 0, 0, 0, 0)
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header)
            + chunk(b"IDAT", zlib.compress(bytes(raw), 9)) + chunk(b"IEND", b""))


def check_structure(frame):
    lit = lit_count(frame)
    if lit < 2000:
        raise AssertionError(f"frame has {lit} lit pixels, expected > 2000")
    if lit > 8000:
        raise AssertionError(f"frame is almost full ({lit} lit pixels)")
    top = sum(bin(frame[p * 128 + x]).count("1") for p in range(4) for x in range(128))
    bottom = lit - top
    if top == 0 or bottom == 0:
        raise AssertionError(f"frame lacks ceiling or floor (top={top}, bottom={bottom})")
    walls = sum(1 for x in range(128)
                if sum(bin(frame[p * 128 + x]).count("1") for p in range(8)) >= 32)
    if walls < 8:
        raise AssertionError(f"only {walls} columns look like walls")
    hud = sum(bin(frame[7 * 128 + x]).count("1") for x in range(128))
    hp_band = sum(bin(frame[7 * 128 + x]).count("1") for x in range(11, 20))
    ammo_band = sum(bin(frame[7 * 128 + x]).count("1") for x in range(48, 57))
    if hud < 20 or hud > 400:
        raise AssertionError(f"HUD strip has {hud} lit pixels, expected 20..400")
    if hp_band == 0 or ammo_band == 0:
        raise AssertionError(f"HUD digits missing (hp={hp_band}, ammo={ammo_band})")
    return {"lit": lit, "top": top, "bottom": bottom, "wall_columns": walls, "hud": hud}


def check_intermission(frame):
    lit = lit_count(frame)
    if lit < 100 or lit > 3000:
        raise AssertionError(f"intermission has {lit} lit pixels, expected 100..3000")
    return {"lit": lit, "top": 0, "bottom": 0, "wall_columns": 0, "hud": 0}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--qemu", type=Path, required=True)
    parser.add_argument("--bin", type=Path, required=True)
    parser.add_argument("--elf", type=Path, required=True)
    parser.add_argument("--pbm", type=Path, required=True)
    parser.add_argument("--png", type=Path, required=True)
    parser.add_argument("--expect-state", type=int, default=2)
    parser.add_argument("--expect-tick", type=int)
    parser.add_argument("--expect-status", type=int)
    parser.add_argument("--timeout", type=float, default=120)
    parser.add_argument("--intermission", action="store_true",
                        help="final frame is the exit summary screen")
    parser.add_argument("--print", action="append", default=[],
                        metavar="NAME", help="print 32-bit word of luch.static.NAME")
    parser.add_argument("--expect", action="append", default=[],
                        metavar="NAME=VALUE", help="32-bit word of luch.static.NAME")
    args = parser.parse_args()

    validate_image(args.bin, args.elf)
    state_address = elf_symbol(args.elf, "luch_program_state")
    frame_address = elf_symbol(args.elf, FRAME)
    tick_address = elf_symbol(args.elf, TICK)
    status_address = elf_symbol(args.elf, STATUS) if args.expect_status is not None else None

    with socket.socket() as server:
        server.bind(("127.0.0.1", 0))
        port = server.getsockname()[1]
    qemu = [str(args.qemu), "-M", "netduinoplus2", "-display", "none", "-serial", "none",
            "-monitor", "none", "-qmp", f"tcp:127.0.0.1:{port},server=on,wait=off",
            "-device", f"loader,file={args.bin},addr=0x00000000,force-raw=on",
            "-device", f"loader,file={args.bin},addr=0x20000000,force-raw=on"]
    process = subprocess.Popen(qemu, stdout=subprocess.DEVNULL, stderr=subprocess.PIPE)
    try:
        deadline = time.monotonic() + args.timeout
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
            if "QMP" not in read_message(stream):
                raise RuntimeError("invalid QMP greeting")
            send(sock, stream, "qmp_capabilities")
            state = 0
            while time.monotonic() < deadline:
                state = read_words(sock, stream, state_address, 1)[0]
                if state == args.expect_state or state in (3, 4):
                    break
                time.sleep(0.05)
            if state != args.expect_state:
                raise AssertionError(f"state {state}, expected {args.expect_state}")
            words = read_words(sock, stream, frame_address, 256)
            frame = b"".join(struct.pack("<I", word) for word in words)
            tick = read_words(sock, stream, tick_address, 1)[0]
            if args.expect_tick is not None and tick != args.expect_tick:
                raise AssertionError(f"tick {tick}, expected {args.expect_tick}")
            if status_address is not None:
                status = read_words(sock, stream, status_address, 1)[0]
                if status != args.expect_status:
                    raise AssertionError(f"status {status}, expected {args.expect_status}")
            printed = []
            for name in args.print:
                address = elf_symbol(args.elf, "luch.static." + name)
                value = read_words(sock, stream, address, 1)[0]
                printed.append(f"{name}={value}")
            for item in args.expect:
                name, text = item.split("=", 1)
                address = elf_symbol(args.elf, "luch.static." + name)
                value = read_words(sock, stream, address, 1)[0]
                if value != int(text, 0) & 0xFFFFFFFF:
                    raise AssertionError(f"{name} {value:#x}, expected {text}")
            sock.sendall(b'{"execute":"quit"}\n')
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

    stats = check_intermission(frame) if args.intermission else check_structure(frame)
    data = pbm(frame)
    args.pbm.parent.mkdir(parents=True, exist_ok=True)
    args.png.parent.mkdir(parents=True, exist_ok=True)
    args.pbm.write_bytes(data)
    args.png.write_bytes(png(frame))
    digest = hashlib.sha256(data).hexdigest()
    Path(str(args.pbm) + ".sha256").write_text(f"{digest}  {args.pbm.name}\n")
    print(f"state={state} tick={tick} lit={stats['lit']} top={stats['top']} "
          f"bottom={stats['bottom']} wall_columns={stats['wall_columns']} "
          f"hud={stats['hud']} sha256={digest}"
          + (" " + " ".join(printed) if printed else ""))


if __name__ == "__main__":
    main()
