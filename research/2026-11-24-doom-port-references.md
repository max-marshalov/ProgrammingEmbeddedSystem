# Doom на STM32F427: референсы для порта

Дата: 2026-11-24. Задача: issue #8 — перенести сильно урезанный Doom на Luch/стенд SDK-1.1M, заменить графику псевдографикой. Отчёт фиксирует, что читать и какие бюджеты проверять; факты с источниками — в `knowledge-base/doom-port-on-256-kb-mcu/`.

## Целевые ограничения

- STM32F427VIT6: 2 MiB flash, 192 KiB general SRAM (SRAM1 112 + SRAM2 16 + SRAM3 64) + 64 KiB CCM. CCM виден только CPU и не виден DMA; всего 256 KiB, но DMA-доступно 192 KiB.
- Внешней RAM в базовом стенде нет. OLED 128x64 SSD1306 на I2C1 (0x3C), reset через PCA9538 P0; клавиатура 3x4.
- Полный кадр OLED: 1024 B; проверенное время — 23 мс на 400 кГц, 94 мс на 100 кГц.
- cLab загружает образ в RAM (около 8 с), поэтому для Doom+WAD нужен отдельный `flash`-профиль, а не обычная загрузка.
- Luch: нет сырых указателей, динамической памяти, функций-значений; нет `i64`/`u64`; `enum` — 1 байт; `ref` нельзя хранить в поле структуры, элементе массива, `const`/`static`. Нужны статические арены, индексы и `switch` вместо таблиц action-функций; 16.16 fixed multiply без 64-битного промежуточного типа — отдельная задача. Отдельно: `statenum_t` в Doom содержит 967 вариантов, поэтому индекс состояния — `u16`, а не `enum` (в enum максимум 255).

## Рекомендуемый порядок

| # | Проект | Роль | Что читать |
|---|---|---|---|
| 1 | [embeddedDOOM](https://github.com/cnlohr/embeddedDOOM) | скелет минимального движка | `i_video.c`, `i_system.c`, `stubs.h`, список вырезанных фич; WAD в rodata, нет file I/O |
| 2 | [Calico Doom](https://github.com/team-eternity/calico-doom) (C-порт Jaguar Doom) | компактная полная game logic | `p_*`, `r_*`, `d_main.c`; меньше контента и фич, чем в PC-Doom |
| 3 | [d32xr](https://github.com/viciious/d32xr) | доказательство бюджета 256 KiB | `r_main.c` (low-res, Potato), `w_wad.c`, `crt0.s`, Makefile с WAD в ROM |
| 4 | [GBADoom](https://github.com/doomhack/GBADoom) | ARM + 256 KiB, полный рендер | PrBoom-производные `p_*`/`r_*`, `GbaWadUtil`, linker/memory map |
| 5 | [RP2040 Doom](https://github.com/kilograham/rp2040-doom) + [Smallest-Doom](https://github.com/GorGylka/Smallest-Doom) | 2 MiB flash, WAD, mono | `whd_gen`, сборка `doom_tiny`, форк 72x40; раскладка flash и дисплея |
| 6 | [Doom8088](https://github.com/FrenkelS/Doom8088) + [jWadUtil](https://github.com/FrenkelS/jWadUtil) | максимальные сокращения и text mode | `i_vtext.c`, `#ifdef`-список вырезанного, препроцессор WAD |
| 7 | [Chocolate Doom](https://github.com/chocolate-doom/chocolate-doom) / [PrBoom](https://github.com/coelckers/prboom-plus) | эталон vanilla-семантики | `info.c`, `p_*`, `r_*` — сверять поведение, не бюджет |
| 8 | [doomgeneric](https://github.com/ozkl/doomgeneric) | шаблон platform layer | `DG_*` API; `MIN_RAM` 6 MiB, 640x400 — бюджет не брать |

Лицензии по решению проекта не являются критерием: это студенческая работа, ничего не публикуется и не распространяется. Лицензионные факты оставлены только как provenance.

## Ключевые цифры

- **embeddedDOOM**: `.text` 108 536 B, `.data` 45 600 B, `.bss` 170 992 B, WAD 5 685 632 B в `.rodata`; heap рекомендован 294 912 B (минимум 120 KiB, E1M6 ~280 KiB), заявленный теоретический бюджет 384 KiB. 32-bit only; экран/ввод меняются через `i_video.c`/`i_system.c`.
- **d32xr**: 256 KiB SDRAM + ROM; бинарь движка ~210 KiB, WAD дописан после него в ROM; 128x144…252x144, Potato-режим с плоскими полами/потолками.
- **GBADoom**: 256 KiB EWRAM + 32 KiB IWRAM + 96 KiB VRAM; WAD зашит в ROM через `GbaWadUtil`; полный рендер с освещением и текстурами, ~35 fps в простых местах.
- **RP2040 Doom**: 264 KiB SRAM, 2 MiB flash; WAD 4098 KiB → 1758 KiB; движок+статика занимают 256 KiB, остаётся 34 KiB; zone ≤45 KiB, heap 58 KiB, display ~180 KiB; upstream требует dual core, PIO VGA, 270 МГц и XIP.
- **Doom8088**: 8088/286, text 40x25/80x25/80x43/80x50 (16 цветов) и MDA 80x25 2 цвета; CGA/EGA/VGA; нет текстурных полов/потолков, освещения, сохранений, мультиплеера, PWAD, мыши.
- **WAD**: shareware `DOOM1.WAD` — 4 196 020 B, больше 2 MiB flash. RP2040-сжатие даёт 1758 KiB; псевдографика режет патчи 1880 KiB → 851 KiB, так что подмножество геометрии должно уложиться заметно ниже 1 MiB.
- **Дисплей**: 128x64 1-bit Doom читаем и играбелен; потоковый вариант использовал 1024-байтный кадр и 15–20 fps, лучшим признан Atkinson, далее Bayer 2x2 и Floyd–Steinberg. Это довод за прямой 1-bit рендер, а не за сетку 4x4/8x8.

## Что не подходит

- `stm32doom` (F429, 8 MiB SDRAM, 320x240, USB FAT32), `automower-doom` (F469, `.bss` 5 482 632 B), `bane9/STM32DISCOVERY_DOOM` (F429 + USB) — внешняя RAM/накопитель, не бюджет 256 KiB.
- `rota1001/stm32h7-baremetal-doom` — 1 MiB SRAM + 16 MiB QSPI, другой бюджет.
- `espressif/esp32-doom` — 4 MiB PSRAM.
- `QC20/Doom-run-on-Arduino-Pro-Mini-and-SSD1306`, `chayantank/esp32-doom`, `Metrix187/esp32-c3-doom` — raycaster'ы, не Doom; только как fallback, если BSP не влезет.
- `doomgeneric` — 6 MiB zone; полезен только как пример `DG_*`-интерфейса.

## Первый спайк

1. Взять E1M1, вытащить только геометрию: `VERTEXES`, `LINEDEFS`, `SIDEDEFS`, `SECTORS`, `SEGS`, `SSECTORS`, `NODES`; текстуры/патчи не грузить.
2. Переложить в статические массивы Luch; проверить, что таблицы вершин/секторов/сегментов не требуют указателей и что обход BSP выражается индексами.
3. Отрисовать стены/полы/потолки в 128x64 1-bit без текстур: плоские цвета + дизеринг; кадр 1024 B.
4. Добавить движение игрока, коллизии и клавиатуру; мобов/оружие/звук не трогать.
5. Замерить SRAM/flash и время кадра; только после этого добавлять `mobj`, оружие и упрощённый AI.

## Открытые вопросы

- Чем считать 16.16 multiply без `i64`: разбиением на 32-битные половины, `float32`-расширением (R-FLOAT-1, статус proposed) или inline asm; от этого зависит вся fixed-point математика.
- `enum` не вмещает `statenum_t` (967 > 255): для состояний использовать `u16`-индексы и таблицу `states[]`; action-функции — маленький enum + `switch`. Проверить, сколько состояний останется после вырезания оружия/монстров, но проектировать под `u16` сразу.
- Поддерживает ли Luch статическую инициализацию больших массивов структур и `@addr_of` для OLED/MMIO без нарушения правил; проверить на маленьком примере до порта.
- Где держать WAD-подмножество: flash-образ cLab или отдельный загрузчик; сколько занимает образ с геометрией E1M1.
- Успевает ли BSP-рендер в 23 мс I2C-кадра при 400 кГц; если нет — снижать частоту обновления или разрешение.
- Нужен ли звук: buzzer/PC speaker или ничего; в ресёрче не проверялось.

## Источники

- `docs/hardware.md`, `docs/language_spec.md`, `specs/2026-10-29-standalone-f427.md`.
- `knowledge-base/doom-port-on-256-kb-mcu/findings.md` — 15 фактов с ссылками.
- Репозитории из таблицы выше; конкретные файлы указаны в колонке «Что читать».
