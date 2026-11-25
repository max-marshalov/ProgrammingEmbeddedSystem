# Summary

## Status

Reconnaissance complete; implementation not started.

## Work Completed

- Прочитан репозиторий: контракт агента, `docs/hardware.md`, требования,
  компилятор, рантайм, тетрис, knowledge-base.
- Собраны параметры SDK-1.1M Type 427 и профиля QEMU `netduinoplus2`.
- Проверено на QEMU 11.1.3: loader кладёт данные в CCM `0x10000000` и flash
  `0x08000000`–`0x080FFFFF`; `0x08100000` вне модели.
- Записан `knowledge-base/doom-port-target-baseline.md`.
- Заархивирован запрос в `prompts/2026-11-25/033316-f140f6b62be1.md`.

## Current State

Ключевой вывод: дисплей 128×64 1-бит и I2C ограничивают игру 10–43 кадрами/с,
полный DOOM1.WAD (4.2 МиБ) не помещается в 2 МиБ flash, а QEMU-образ — 126 КиБ.
Нужен урезанный формат двух уровней и отдельный QEMU board-слой.

## Research 2026-11-25

- Изучены зрелые урезанные порты: RP2040 Doom (264 КиБ RAM, 2 МиБ flash,
  полный WAD, 30–35 fps), GBADoom (32 КиБ IWRAM + 256 КиБ EWRAM, E1–E3),
  Doom8088 (64 КиБ EMS + 1507 КиБ XMS, E1, CGA 640×200 2 цвета),
  SquareDoom/Doom Spectrum 128 (ZX 128K, 256×192 1 бит, 8 уровней, ~6 fps).
- Разобран реальный `DOOM1.WAD`: 4 196 020 B; E1M1+E1M2 — 170 188 B map data,
  64 wall textures / 119 patches / 35 flats; сырой 8-битный набор 910 640 B.
- Оценка 1-битного набора двух уровней: ~0.44 МиБ без звука, ~0.71 МиБ с
  4-бит ADPCM; с кодом ~0.25–0.3 МиБ помещается в 2 МиБ flash.
- Найдены 128×64-прецеденты: NU40 DK 24 fps (23 мс I2C + 19 мс math),
  Arduino Pro Mini 15 fps, ESP32 ~15 fps, 1-Bit Doom 15–20 fps stream;
  Atkinson — лучший дизеринг, Bayer 2×2 — дешёвый.
- Записан `knowledge-base/doom-port-research.md`; INDEX пересобран.
- Уточнение: `jWadUtil` 2-цветные классы не 1-битные (2 бита/пиксель), нужен
  свой 1-битный конвертер.

## Decisions 2026-11-25

- Звук пока не нужен: музыка и SFX исключены, бюджет двух уровней ~0.44 МиБ.
- Дизеринг: Atkinson для ассетов и предвычисленных карт освещения.
- Картинка: полный 128×64, без letterbox и растяжения 4:3; квадратные
  пиксели, расширенный FOV, минимальный HUD-overlay.

## Remaining Follow-Ups

- Захватить задачу порта в `tasks/` и спецификацию.
- Собрать компилятор (`sh tools/build-app.sh`).
- Решить формат уровней и способ доставки ресурсов в QEMU.
- Реализовать engine, рендер в 1 бит, board-слой и QEMU-обвязку.
