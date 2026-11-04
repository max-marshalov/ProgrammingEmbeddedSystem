#!/usr/bin/env python3
"""Разбор CCM-трассы sdk11m-probe и проверка CRC.

Заголовок (32 байта): magic, count, capacity, crc, state, reserved[3].
Запись (16 байт): cycles, tag, a, b.
CRC — не zlib: XOR 0xFFFFFFFF после каждого байта, покрывает заголовок
(с обнулённым полем crc) и count записей.
"""

import argparse
import struct
import sys

MAGIC = 0x4C554348
HEADER = struct.Struct("<8I")
ENTRY = struct.Struct("<4I")

TAGS = {
    1: "BOOT",
    2: "CLOCK",
    3: "WORK",
    4: "DELAY",
    5: "UART",
    6: "ERROR",
    7: "LED",
    8: "DONE",
    9: "IRQ",
    10: "I2C",
    11: "CRITICAL",
}


def _table():
    poly = 0xEDB88320
    out = []
    for i in range(256):
        c = i
        for _ in range(8):
            c = (poly ^ (c >> 1)) if (c & 1) else (c >> 1)
        out.append(c & 0xFFFFFFFF)
    return out


TABLE = _table()


def crc32(data: bytes, crc: int = 0) -> int:
    for b in data:
        crc = ((crc >> 8) & 0x00FFFFFF) ^ TABLE[(crc ^ b) & 0xFF]
        crc ^= 0xFFFFFFFF
    return crc & 0xFFFFFFFF


def selftest() -> None:
    got = crc32(b"123456789")
    if got != 0x10727FA2:
        raise SystemExit(f"CRC selftest failed: {got:#010x}")


def main() -> int:
    p = argparse.ArgumentParser()
    p.add_argument("dump", help="бинарный дамп CCM, начиная с 0x10000000")
    p.add_argument("--raw", action="store_true", help="печатать все записи")
    args = p.parse_args()

    selftest()
    data = open(args.dump, "rb").read()
    if len(data) < HEADER.size:
        print(f"dump too short: {len(data)}", file=sys.stderr)
        return 1

    magic, count, capacity, stored_crc, state, r0, r1, r2 = HEADER.unpack_from(data)
    if magic != MAGIC:
        print(f"bad magic {magic:#010x}, expected {MAGIC:#010x}", file=sys.stderr)
        return 1
    if count > capacity or capacity > 4096:
        print(f"bad count={count} capacity={capacity}", file=sys.stderr)
        return 1

    need = HEADER.size + count * ENTRY.size
    if len(data) < need:
        print(f"dump too short for {count} entries: {len(data)} < {need}", file=sys.stderr)
        return 1

    body = bytearray(data[:need])
    body[12:16] = b"\x00\x00\x00\x00"
    got_crc = crc32(bytes(body))
    ok = got_crc == stored_crc

    print(f"magic=LUCH count={count}/{capacity} state={state} "
          f"crc={stored_crc:#010x} calc={got_crc:#010x} "
          f"{'OK' if ok else 'MISMATCH'}")

    for i in range(count):
        cycles, tag, a, b = ENTRY.unpack_from(data, HEADER.size + i * ENTRY.size)
        name = TAGS.get(tag, f"TAG{tag}")
        if args.raw or name in {"BOOT", "CLOCK", "WORK", "DELAY", "UART",
                                "ERROR", "DONE", "IRQ", "I2C", "CRITICAL"}:
            print(f"{i:3d} {cycles:10d} {name:6s} a={a:#010x} b={b:#010x}")

    return 0 if ok else 2


if __name__ == "__main__":
    raise SystemExit(main())
