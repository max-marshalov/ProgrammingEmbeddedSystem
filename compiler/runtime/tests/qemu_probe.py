#!/usr/bin/env python3
"""Проверка состояния прошивки в QEMU через QMP без изменений в образе."""

import argparse
import json
import re
import socket
import struct
import subprocess
import sys
import time
from pathlib import Path


def validate_image(binary: Path, elf: Path):
    """Не считать успешным запуск BIN, не соответствующего переданному ELF."""
    image = binary.read_bytes()
    data = elf.read_bytes()
    if data[:6] != b"\x7fELF\x01\x01" or struct.unpack_from("<H", data, 18)[0] != 40:
        raise ValueError("expected a 32-bit little-endian ARM ELF")
    if len(image) < 8:
        raise ValueError("binary does not contain a vector table")
    stack, reset = struct.unpack_from("<II", image)
    entry = struct.unpack_from("<I", data, 24)[0]
    if stack != 0x20020000 or reset != entry or not (reset & 1):
        raise ValueError("binary vector table does not match the QEMU ELF")
    phoff = struct.unpack_from("<I", data, 28)[0]
    phsize, count = struct.unpack_from("<HH", data, 42)
    checked = 0
    for index in range(count):
        ph = struct.unpack_from("<8I", data, phoff + index * phsize)
        kind, offset, _, address, size = ph[:5]
        if kind != 1 or size == 0:  # Только содержимое загружаемых сегментов.
            continue
        start = address - 0x20000000
        if start < 0 or start + size > len(image) or image[start:start + size] != data[offset:offset + size]:
            raise ValueError("ELF and BIN contain different loadable bytes")
        checked += 1
    if checked == 0:
        raise ValueError("ELF has no loadable bytes")


def elf_symbol(path: Path, wanted: str) -> int:
    data = path.read_bytes()
    if data[:6] != b"\x7fELF\x01\x01":
        raise ValueError("expected a 32-bit little-endian ELF")
    machine = struct.unpack_from("<H", data, 18)[0]
    if machine != 40:
        raise ValueError("expected EM_ARM")
    sections_offset = struct.unpack_from("<I", data, 32)[0]
    section_size, section_count = struct.unpack_from("<HH", data, 46)
    sections = [struct.unpack_from("<10I", data, sections_offset + i * section_size)
                for i in range(section_count)]
    for section in sections:
        if section[1] != 2:  # SHT_SYMTAB
            continue
        strings = sections[section[6]]
        table = data[strings[4]:strings[4] + strings[5]]
        for offset in range(section[4], section[4] + section[5], section[9]):
            name, value, _, _, _, index = struct.unpack_from("<IIIBBH", data, offset)
            end = table.find(b"\0", name)
            if index and end >= 0 and table[name:end] == wanted.encode("ascii"):
                return value
    raise ValueError(f"symbol {wanted!r} not found in {path}")


def read_message(stream):
    while True:
        line = stream.readline()
        if not line:
            raise RuntimeError("QEMU closed its monitor")
        message = json.loads(line)
        if "event" not in message:
            return message


def send(sock, stream, command, arguments=None):
    request = {"execute": command}
    if arguments:
        request["arguments"] = arguments
    sock.sendall(json.dumps(request).encode("ascii") + b"\n")
    response = read_message(stream)
    if "error" in response:
        raise RuntimeError(str(response["error"]))
    return response.get("return")


def read_word(sock, stream, address):
    result = send(sock, stream, "human-monitor-command", {"command-line": f"xp /1wx 0x{address:x}"})
    match = re.search(r":\s*(0x[0-9a-fA-F]+)", result)
    if not match:
        raise RuntimeError(f"unexpected monitor output: {result!r}")
    return int(match.group(1), 16)


def run(
    qemu: Path,
    binary: Path,
    elf: Path,
    expected_state: int,
    expected_error: int | None,
    loads: list[tuple[int, Path]] | None = None,
    expects: list[tuple[int, int]] | None = None,
    dumps: list[tuple[int, int, Path]] | None = None,
    timeout: float = 10.0,
    qemu_args: list[str] | None = None,
):
    validate_image(binary, elf)
    state_address = elf_symbol(elf, "luch_program_state")
    error_address = elf_symbol(elf, "luch_error_code") if expected_error is not None else None
    try:
        fault_address = elf_symbol(elf, "luch_fault_status")
    except (ValueError, struct.error):
        fault_address = None
    with socket.socket() as server:
        server.bind(("127.0.0.1", 0))
        port = server.getsockname()[1]
    # Первую копию QEMU читает при reset, вторую исполняет по адресу линковки.
    args = [str(qemu), "-M", "netduinoplus2", "-display", "none", "-serial", "none",
            "-monitor", "none", "-qmp", f"tcp:127.0.0.1:{port},server=on,wait=off"]
    args.extend(qemu_args or [])
    args += ["-device", f"loader,file={binary},addr=0x00000000,force-raw=on",
             "-device", f"loader,file={binary},addr=0x20000000,force-raw=on"]
    for address, path in loads or []:
        args += ["-device", f"loader,file={path},addr=0x{address:x},force-raw=on"]
    process = subprocess.Popen(args, stdout=subprocess.DEVNULL, stderr=subprocess.PIPE)
    try:
        deadline = time.monotonic() + timeout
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
            greeting = read_message(stream)
            if "QMP" not in greeting:
                raise RuntimeError("invalid QMP greeting")
            send(sock, stream, "qmp_capabilities")
            state = 0
            while time.monotonic() < deadline:
                state = read_word(sock, stream, state_address)
                if state == expected_state:
                    break
                time.sleep(0.05)
            if state == 4:
                if fault_address is not None:
                    fault = read_word(sock, stream, fault_address)
                    print(f"QEMU state=4 fault=0x{fault:08x}", file=sys.stderr)
                print(f"QEMU state=4 cfsr=0x{read_word(sock, stream, 0xE000ED28):08x}", file=sys.stderr)
                print(f"QEMU state=4 hfsr=0x{read_word(sock, stream, 0xE000ED2C):08x}", file=sys.stderr)
                print(f"QEMU state=4 mmfar=0x{read_word(sock, stream, 0xE000ED34):08x}", file=sys.stderr)
                print(f"QEMU state=4 bfar=0x{read_word(sock, stream, 0xE000ED38):08x}", file=sys.stderr)
            if state != expected_state:
                for address, size, path in dumps or []:
                    send(sock, stream, "pmemsave", {"val": address, "size": size, "filename": str(path)})
                raise AssertionError(f"state {state}, expected {expected_state}")
            if error_address is not None:
                error = read_word(sock, stream, error_address)
                if error != expected_error:
                    raise AssertionError(f"error {error}, expected {expected_error}")
            for address, expected in expects or []:
                value = read_word(sock, stream, address)
                if value != expected:
                    raise AssertionError(f"word at 0x{address:08x} is 0x{value:08x}, expected 0x{expected:08x}")
            for address, size, path in dumps or []:
                send(sock, stream, "pmemsave", {"val": address, "size": size, "filename": str(path)})
            print(f"QEMU state={state}" + (f" error={expected_error}" if expected_error is not None else ""))
            # QEMU may close QMP without replying to quit. Require successful
            # process termination instead of treating that close as a failure.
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


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--qemu", type=Path, required=True)
    parser.add_argument("--bin", type=Path, required=True)
    parser.add_argument("--elf", type=Path, required=True)
    parser.add_argument("--state", type=int, required=True)
    parser.add_argument("--timeout", type=float, default=10.0)
    parser.add_argument(
        "--qemu-arg",
        action="append",
        default=[],
        metavar="ARG",
        help="append a raw QEMU argument before guest image loaders",
    )
    parser.add_argument("--error", type=int)
    parser.add_argument(
        "--load",
        action="append",
        default=[],
        metavar="ADDR:PATH",
        help="preload a raw file at a physical address, e.g. 0x08040000:assets.bin",
    )
    parser.add_argument(
        "--expect",
        action="append",
        default=[],
        metavar="ADDR:VALUE",
        help="assert a 32-bit word at a physical address, e.g. 0x10010400:0x600d",
    )
    parser.add_argument(
        "--dump",
        action="append",
        default=[],
        metavar="ADDR:SIZE:PATH",
        help="save physical memory to a file after the state is reached",
    )
    args = parser.parse_args()
    loads: list[tuple[int, Path]] = []
    for item in args.load:
        address, separator, path = item.partition(":")
        if not separator:
            parser.error(f"--load expects ADDR:PATH, got {item!r}")
        loads.append((int(address, 0), Path(path).resolve()))
    expects: list[tuple[int, int]] = []
    for item in args.expect:
        address, separator, value = item.partition(":")
        if not separator:
            parser.error(f"--expect expects ADDR:VALUE, got {item!r}")
        expects.append((int(address, 0), int(value, 0)))
    dumps: list[tuple[int, int, Path]] = []
    for item in args.dump:
        address, separator, rest = item.partition(":")
        size, separator2, path = rest.partition(":")
        if not separator or not separator2:
            parser.error(f"--dump expects ADDR:SIZE:PATH, got {item!r}")
        dumps.append((int(address, 0), int(size, 0), Path(path).resolve()))
    try:
        run(args.qemu, args.bin.resolve(), args.elf, args.state, args.error,
            loads, expects, dumps, args.timeout, args.qemu_arg)
    except (OSError, ValueError, RuntimeError, TimeoutError, AssertionError, struct.error, IndexError) as exc:
        print(str(exc), file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
