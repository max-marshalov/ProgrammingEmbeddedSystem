#!/usr/bin/env python3
"""
clab_decode.py — разбор буферов трассы ITMO.cLab.

Задача инструмента — показать то, что увидит веб-интерфейс cLab
после загрузки образа, не дожидаясь самой загрузки. Источником
служит дамп памяти CCM, снятый после прогона в QEMU, либо статический
разбор самого .bin.

Контракт (docs/vendor/SDK_cLAB, Core/Inc/trace.h):

    0x10000000  CRC32                u32
    0x10000004  traceinfo            4 x u32:
                  tracelog_size      в БАЙТАХ, +8 на запись
                  printlog_size      в байтах
                  dumpbuf_size       в байтах
                  task_id
    0x10000014  tracelog[]           { u32 timecode, u32 eventcode }
    0x10005000  поток кадров print   [ u32 мкс ][ u8 len ][ байты ]
    0x1000A000  поток кадров dump    [ u32 мкс ][ u16 size ][ байты ]

eventcode = (1 << 16) | (value << 8) | id

Использование:
    uv run tools/clab_decode.py ccm-qemu.bin --source qemu
    uv run tools/clab_decode.py build/probe.bin --source image
"""

from __future__ import annotations

import argparse
import struct
import sys
import zlib
from dataclasses import dataclass, field
from pathlib import Path

# --------------------------------------------------------------------------
# Адреса и коды (должны совпадать с include/clab_trace.h)
# --------------------------------------------------------------------------

CCM_SIZE = 0x10000

TRACECRC_ADDR = 0x10000000
TRACEINFO_ADDR = 0x10000004
TRACELOG_ADDR = 0x10000014
PRINTDATA_ADDR = 0x10005000
DUMPBUF_ADDR = 0x1000A000

LOAD_ADDR = 0x2000D000
LOAD_SIZE = 76 * 1024

EVENT_NAMES = {
    0x01: "LED1",
    0x02: "LED2",
    0x03: "LED3",
    0x04: "PRINT",
    0x05: "DUMP",
    **{0x10 + i: f"P{i}" for i in range(10)},
}


# --------------------------------------------------------------------------
# CRC32 в соглашении SDK_cLAB — НЕ zlib
#
# Полином — 0xEDB88320 (отражённый CRC-32/ISO-HDLC). Раньше здесь стояло
# 0xEDB8832, то же число без последней цифры. Ошибка была не случайной:
# при таком полиноме алгоритм всё равно не совпадает с zlib, так что
# проверка «сумма отличается от zlib» утечку не выдавала. Замечено только
# сверкой с эталонной программой: та записала 0xE816A333, а расчёт давал
# 0xF6D0F4D9. Та же опечатка была в src/crc32.c — обе стороны исправлены.
# --------------------------------------------------------------------------

_CRC_POLY = 0xEDB88320


def _build_table() -> list[int]:
    table = []
    for i in range(256):
        c = i
        for _ in range(8):
            c = (_CRC_POLY ^ (c >> 1)) if (c & 1) else (c >> 1)
        table.append(c)
    return table


_CRC_TABLE = _build_table()


def crc32_clab(buf: bytes, crc: int = 0) -> int:
    """Алгоритм ровно из Core/Src/crc32.c эталонного проекта."""
    for b in buf:
        crc = ((crc >> 8) & 0x00FFFFFF) ^ _CRC_TABLE[(crc ^ b) & 0xFF]
        crc ^= 0xFFFFFFFF
    return crc & 0xFFFFFFFF


# --------------------------------------------------------------------------
# Разбор
# --------------------------------------------------------------------------

@dataclass
class TraceEvent:
    index: int
    timecode: int
    event_id: int
    value: int
    version: int

    @property
    def name(self) -> str:
        return EVENT_NAMES.get(self.event_id, f"?{self.event_id:#04x}")


@dataclass
class Trace:
    crc_stored: int = 0
    tracelog_size: int = 0
    printlog_size: int = 0
    dumpbuf_size: int = 0
    task_id: int = 0
    events: list[TraceEvent] = field(default_factory=list)
    prints: list[tuple[int, str]] = field(default_factory=list)
    dumps: list[tuple[int, int]] = field(default_factory=list)
    problems: list[str] = field(default_factory=list)

    @property
    def trace_span(self) -> int:
        return 16 + self.tracelog_size

    @property
    def crc_expected(self) -> int:
        raise NotImplementedError


def parse_ccm(data: bytes) -> Trace:
    tr = Trace()

    tr.crc_stored = struct.unpack_from("<I", data, TRACECRC_ADDR - 0x10000000)[0]
    (
        tr.tracelog_size,
        tr.printlog_size,
        tr.dumpbuf_size,
        tr.task_id,
    ) = struct.unpack_from("<4I", data, TRACEINFO_ADDR - 0x10000000)

    # --- записи трассы ---
    if tr.tracelog_size % 8 != 0:
        tr.problems.append(
            f"tracelog_size={tr.tracelog_size} не кратен 8 — "
            "заголовок записан некорректно или программа упала в середине"
        )

    n_events = tr.tracelog_size // 8
    trace_capacity = PRINTDATA_ADDR - TRACELOG_ADDR
    if tr.tracelog_size > trace_capacity:
        tr.problems.append(
            f"трасса переполнила буфер: {tr.tracelog_size} > {trace_capacity} байт "
            f"(запись задела область print по {PRINTDATA_ADDR:#010x})"
        )

    for i in range(min(n_events, trace_capacity // 8)):
        off = TRACELOG_ADDR - 0x10000000 + i * 8
        timecode, eventcode = struct.unpack_from("<II", data, off)
        tr.events.append(
            TraceEvent(
                index=i,
                timecode=timecode,
                event_id=eventcode & 0xFF,
                value=(eventcode >> 8) & 0xFF,
                version=(eventcode >> 16) & 0xFF,
            )
        )

    for ev in tr.events:
        if ev.version != 0x01:
            tr.problems.append(
                f"запись {ev.index}: маркер версии формата 0x{ev.version:02x}, "
                "ожидался 0x01 — кодирование отличается от эталонного"
            )

    # --- кадры print ---
    # Смещения внутри дампа CCM отсчитываются от его начала (0x10000000),
    # а не от начала буфера print: буфер начинается с 0x5000.
    base = PRINTDATA_ADDR - 0x10000000
    capacity = DUMPBUF_ADDR - PRINTDATA_ADDR
    off = base
    end = base + min(tr.printlog_size, capacity)
    while off + 5 <= end:
        timecode = struct.unpack_from("<I", data, off)[0]
        length = data[off + 4]
        body_at = off + 5
        if body_at + length > end:
            tr.problems.append(
                f"кадр print по {off:#x}: заявленная длина {length} "
                "выходит за конец буфера"
            )
            break
        text = data[body_at : body_at + length].decode("ascii", errors="replace")
        tr.prints.append((timecode, text))
        off = body_at + length

    if tr.printlog_size > capacity:
        tr.problems.append(
            f"print переполнил буфер: {tr.printlog_size} > {capacity} байт "
            f"(запись задела область dump по {DUMPBUF_ADDR:#010x})"
        )

    # --- кадры dump (только заголовки) ---
    off = DUMPBUF_ADDR - 0x10000000
    end = off + tr.dumpbuf_size
    while off + 6 <= end and off + 6 <= CCM_SIZE:
        timecode = struct.unpack_from("<I", data, off)[0]
        size = struct.unpack_from("<H", data, off + 4)[0]
        tr.dumps.append((timecode, size))
        off += 6 + size

    return tr


# --------------------------------------------------------------------------
# Вывод
# --------------------------------------------------------------------------

def fmt_u32(v: int) -> str:
    return f"{v:>10}  {v:#010x}"


def print_report(tr: Trace, ccm: bytes) -> int:
    bad = 0

    print("=" * 72)
    print("ЗАГОЛОВОК traceinfo (0x10000004)")
    print("=" * 72)
    print(f"  tracelog_size  {fmt_u32(tr.tracelog_size)}   записей: {len(tr.events)}")
    print(f"  printlog_size  {fmt_u32(tr.printlog_size)}")
    print(f"  dumpbuf_size   {fmt_u32(tr.dumpbuf_size)}")
    print(f"  task_id        {fmt_u32(tr.task_id)}")

    # --- CRC ---
    print()
    print("=" * 72)
    print("КОНТРОЛЬНАЯ СУММА (0x10000000)")
    print("=" * 72)
    covered = tr.tracelog_size + 16
    region = ccm[TRACEINFO_ADDR - 0x10000000 : TRACEINFO_ADDR - 0x10000000 + covered]
    expected = crc32_clab(region, 0)
    std = zlib.crc32(region) & 0xFFFFFFFF

    print(f"  покрыто             {covered} байт (заголовок + трасса)")
    print(f"  записано программой {tr.crc_stored:#010x}")
    print(f"  ожидается (cLab)    {expected:#010x}")
    print(f"  zlib.crc32          {std:#010x}   <- для сравнения, не подходит")
    if tr.crc_stored == expected:
        print("  ИТОГ                совпадает")
    else:
        print("  ИТОГ                РАСХОЖДЕНИЕ")
        bad += 1

    # --- Event chart ---
    print()
    print("=" * 72)
    print("EVENT CHART")
    print("=" * 72)
    if not tr.events:
        print("  (пусто)")
    else:
        print(f"  {'#':>4}  {'время, мкс':>10}  {'событие':<8} {'значение':>8}")
        print("  " + "-" * 46)
        for ev in tr.events:
            print(f"  {ev.index:>4}  {ev.timecode:>10}  {ev.name:<8} {ev.value:>8}")

        # Мини-график: одна позиция на событие. В QEMU метки времени
        # всегда нулевые (область DWT не смоделирована), поэтому
        # график здесь — это проверка порядка, а не времени.
        glyph = {"LED1": "1", "LED2": "2", "LED3": "3", "PRINT": "P", "DUMP": "D"}
        line = "".join(glyph.get(e.name, "*") for e in tr.events)
        print()
        print(f"  порядок событий: {line}")
        if all(e.timecode == 0 for e in tr.events):
            print("  метки времени нулевые — это ожидаемо для QEMU:")
            print("  область DWT (0xE0001000) не смоделирована (см. docs/hardware.md).")
            print("  Проверка времени возможна только на реальном cLab — это H6.")
        else:
            span = tr.events[-1].timecode - tr.events[0].timecode
            print(f"  размах {span} мкс")

    # --- Terminal ---
    print()
    print("=" * 72)
    print("TERMINAL")
    print("=" * 72)
    if not tr.prints:
        print("  (пусто)")
    else:
        for timecode, text in tr.prints:
            print(f"  [{timecode:>10} мкс] {text}")

    if tr.dumps:
        print()
        print(f"  кадров dump: {len(tr.dumps)}")
        for timecode, size in tr.dumps:
            print(f"  [{timecode:>10} мкс] {size} байт")

    # --- Проблемы ---
    if tr.problems:
        print()
        print("=" * 72)
        print("ЗАМЕЧАНИЯ")
        print("=" * 72)
        for p in tr.problems:
            print(f"  ! {p}")
            bad += 1

    print()
    return bad


# --------------------------------------------------------------------------
# Статический разбор .bin
# --------------------------------------------------------------------------

def inspect_image(blob: bytes, path: Path) -> int:
    bad = 0
    size = len(blob)

    print("=" * 72)
    print(f"ОБРАЗ {path}  ({size} байт)")
    print("=" * 72)

    print()
    print("  загрузка в ОЗУ")
    print(f"    адрес              {LOAD_ADDR:#010x}")
    print(f"    размер области     {LOAD_SIZE} байт ({LOAD_SIZE // 1024} КБ)")
    print(f"    размер образа      {size} байт")
    print(f"    запас              {LOAD_SIZE - size} байт")
    if size > LOAD_SIZE:
        print("    ! образ не помещается в область загрузки")
        bad += 1

    print()
    print("  первые слова образа (их читает загрузчик)")
    if size >= 8:
        sp, pc = struct.unpack_from("<II", blob, 0)
        print(f"    SP                 {sp:#010x}")
        print(f"    PC                 {pc:#010x}  (бит Thumb {'установлен' if pc & 1 else 'НЕ УСТАНОВЛЕН'})")
        if pc & 1 == 0:
            print("    ! бит Thumb не установлен — процессор будет считать это ARM-кодом")
            bad += 1
        if not (LOAD_ADDR <= sp <= LOAD_ADDR + LOAD_SIZE):
            print("    ! SP вне области загрузки")
            bad += 1
        if not (LOAD_ADDR <= (pc & ~1) < LOAD_ADDR + LOAD_SIZE):
            print("    ! PC вне области загрузки")
            bad += 1
    else:
        print("    ! образ меньше двух слов")
        bad += 1

    print()
    print("  проверка, помещается ли образ вместе с резервом стека")
    reserve = 0x200 + 0x400
    if size + reserve > LOAD_SIZE:
        print(f"    ! образ ({size}) + резерв ({reserve}) > {LOAD_SIZE}")
        bad += 1
    else:
        print(f"    образ + резерв стека {size + reserve} из {LOAD_SIZE} — помещается")

    print()
    print("  о трассе по образу сказать нельзя: она пишется в CCM в момент")
    print("  выполнения. Предсказание даёт 'make run' — это прогон в QEMU")
    print("  с последующим разбором дампа CCM.")
    print()
    return bad


# --------------------------------------------------------------------------

def main() -> int:
    ap = argparse.ArgumentParser(description="Разбор трассы ITMO.cLab")
    ap.add_argument("input", type=Path, help="дамп CCM или файл .bin")
    ap.add_argument(
        "--source",
        choices=("qemu", "image", "auto"),
        default="auto",
        help="qemu — дамп памяти CCM (64 КБ); image — сырой .bin; auto — по размеру",
    )
    ap.add_argument("--state", help="пометка образца (для протокола испытаний)")
    args = ap.parse_args()

    if not args.input.is_file():
        print(f"нет файла: {args.input}", file=sys.stderr)
        return 2

    blob = args.input.read_bytes()
    source = args.source
    if source == "auto":
        source = "qemu" if len(blob) == CCM_SIZE else "image"

    if args.state:
        print(f"образец: {args.state}")
        print()

    if source == "image":
        return inspect_image(blob, args.input)

    if len(blob) != CCM_SIZE:
        print(
            f"дамп CCM должен быть {CCM_SIZE} байт, получено {len(blob)}",
            file=sys.stderr,
        )
        return 2

    tr = parse_ccm(blob)
    return print_report(tr, blob)


if __name__ == "__main__":
    sys.exit(main())