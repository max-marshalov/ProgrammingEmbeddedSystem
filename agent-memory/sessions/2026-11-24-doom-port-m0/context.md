# Context

## Task
Issue #8: порт сильно урезанного Doom на Luch/STM32F427. Ветка `feature/doom-port`.
Текущая веха — только M0: контракт платформы, точные команды, бюджет, WAD-план
E1M1, матрица референсов, gate checklist M0–M5, проверка gate-reviewer.
Затем остановка; M1 не начинать.

## Repo Facts
- Источник истины: `research/2026-11-24-doom-port-handoff.md`,
  `research/2026-11-24-doom-port-references.md`,
  `knowledge-base/doom-port-on-256-kb-mcu/findings.md`.
- QEMU-профиль: `netduinoplus2` (F405), 128 KiB SRAM @0x20000000, образ в RAM,
  `_estack=0x20020000`, ASSERT ≥2 KiB стека (`compiler/runtime/qemu.ld`).
- Flash-профиль: F427, 2 MiB @0x08000000, 192 KiB SRAM, `_estack=0x20030000`,
  CCM 64 KiB не подключён (`compiler/runtime/flash.ld`).
- `const`-массивы компилятор материализует на стеке; большие таблицы — только
  `static` (проба `static S[6000]`: `.data` 36 000 B, сборка 1.4 s).
- `.rodata` в ELF не появляется; пулы констант внутри `.text`.
- Gate M1–M5 принимается только по PASS от `gate-reviewer`
  (`.omp/agents/gate-reviewer.md`, модель
  `opencode-go/muse-spark-1.3-contributor:max`, tools read/grep/glob/lsp/bash).
- `docs/` не редактируется; push не делается.

## Constraints
- Бюджет: QEMU ≤128 KiB (фактически SRAM), F427 flash ≤2 MiB,
  SRAM ≤192 KiB, CCM <64 KiB отдельно.
- Полный WAD (4 196 020 B) не грузится и не коммитится.
- Формат кадра 1024 B, SSD1306 page layout, бит 0 — верх страницы.
- Язык: без указателей, динамической памяти, функций-значений, i64/u64;
  состояния — `u16`, действия — enum + switch.
- M6 (железо) не блокирует M1–M5.

## Active Decisions
- Геометрия E1M1 — сгенерированные `static` типизированные массивы в `.data`.
- Индексы `u16`, координаты `i16` map units, углы `u16` BAM.
- `BLOCKMAP`/`REJECT` не эмитятся; коллизии — линейный перебор linedefs.
- В QEMU-путь не входят I2C/GPIO/DWT; ввод — scripted, `DEMO_INPUT`.
- CCM в M1–M5 = 0 B (нет секции и механизма выбора из языка).

## Relevant Paths
- `research/doom-port-status.md` — контракт и чеклист M0.
- `compiler/runtime/{qemu.ld,flash.ld,startup.c,vectors.S}`.
- `compiler/examples/tetris/display.luch` — соглашение кадра.
- `compiler/runtime/tests/qemu_probe.py` — QMP-проверка состояний.
- `specs/2026-10-29-standalone-f427.md` — проверенные факты F427.
