# Context

## Task
Ответить, какие подготовительные работы выполнить до тестирования Doom/Luch на SDK-1.1M Type 427; перечислить практические варианты без доступа к плате.

## Repo Facts
- Ветка `feature/doom-port`, исходное рабочее дерево чистое, HEAD `b77f1b6`.
- Порт: `examples/doom/`, спека `specs/2026-11-25-doom-port.md` (R-DOOM-1).
- Flash-слой собирается; OLED/keypad/timing не проверены на железе.
- Firmware 84,560 B, assets 436,014 B, data+bss 35,232 B (`knowledge-base/doom-status.md`).
- Ассеты читаются по `0x08040000`; код занимает flash до `0x08040000`.
- Combined padded image: 698,158 B (`0xAA72E`), конец `0x080AA72E`.
- Asset sha256: `08841ea05c8ca9269bf3d9b7143b19c522ac81b586ad070a5e6198c13022ba46`.
- Измеренный стенд: 400 kHz полный OLED-кадр 23 ms; RAM-only cLab не подходит для 436 KiB ассетов.

## Constraints
- `docs/` только читать.
- Никаких правок кода, сборок или тестов в этой сессии.
- Не выдавать статические проверки/QEMU за аппаратные.
- Учитывать T-13 как консервативное правило до перепроверки, не как доказанный инвариант платы.

## Active Decisions
- Рекомендован combined Doom+diagnostic image; RAM ladder используется только как sanity check.
- Финальный план включает три controlled trial второй flash-операции на probe images с backup/recovery и журналом результата.
- Отделены подготовка артефакта, диагностический ladder, измерения и review-gate.

## Relevant Paths
- `research/doom-board-preparation.md`
- `examples/doom/README.md`
- `examples/doom/src/platform_flash.luch`
- `examples/doom/src/entry_flash.luch`
- `knowledge-base/doom-status.md`
- `knowledge-base/sdk11m-f427-stand.md`
- `experiments/sdk11m-probe/MANUAL_RUN.md`
- `tasks/T-13.md`, `tasks/T-17.md`
- `tasks/T-20261126-doom-fixed-timestep.md`
