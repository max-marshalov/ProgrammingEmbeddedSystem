# Doom on Luch: архитектура порта

Решения и проверенные факты для `specs/2026-11-25-doom-port.md` (R-DOOM-1).
Обновлено 2026-11-25 после M2. План: `local://doom-port-plan.md`.

## 1. Границы

- Два полных уровня: E1M1 и E1M2, от старта до выхода.
- Полная геометрия, топология, things, триггеры, секреты и выход.
- Все оружие, предметы и монстры, присутствующие в этих уровнях.
- Дисплей 128×64, 1 бит на пиксель, полный кадр, квадратные пиксели,
  расширенный горизонтальный FOV, минимальный HUD.
- Без звука, сохранений, мультиплеера, меню, automap и intermission.
  Смерть и рестарт — минимальные.
- Целевая плата: 2 МиБ flash, 192 КиБ SRAM, 64 КиБ CCM, 168 МГц.
- QEMU: `netduinoplus2`, 1 МиБ flash, 128 КиБ SRAM.

## 2. Почему не полный WAD

`DOOM1.WAD` v1.9 — 4 196 020 байт, больше 2 МиБ flash. Полный WAD нельзя
положить в образ даже без кода. Поэтому ассеты конвертируются заранее в
собственный формат и урезаются только при измеренной нехватке:

1. lossless-упаковка;
2. разрешение текстур/спрайтов;
3. декоративные things;
4. геометрия — только как изменение scope, с записью в spec.

Бюджет ассетов: **443 386 байт** (`0x6C3FA`). Текущий образ после M1 review fixes:
**436 014 байт** (65 текстур, 34 flat, 483 спрайта), запас 7 372 байта.

## 3. Карта памяти

| Область | Адрес | Размер | Содержимое |
|---|---:|---:|---|
| Flash, векторы+код | `0x08000000` | до `0x08040000` | startup, код, rodata |
| Flash, ассеты | `0x08040000` | `0x00080000` | `doom_assets.bin`, read-only |
| Flash, запас | `0x080C0000` | `0x00040000` | резерв/второй банк |
| SRAM | `0x20000000` | 192 КиБ (QEMU: 128 КиБ) | стек, `.data/.bss`, кадр, z-buffer, состояние |
| CCM | `0x10000000` | 64 КиБ | hot-код, таблицы, QEMU tape/frame/state |

QEMU-профиль линкует всё в SRAM `0x20000000..0x20020000`; ассеты подаются
через `-device loader,file=doom_assets.bin,addr=0x08040000,force-raw=on`.
`compiler/runtime/tests/qemu_probe.py` получил `--load ADDR:PATH` для этого.

## 4. Компилятор: проверено

M0 probe (`examples/doom/src/probes/probe_m0.luch`) проходит в QEMU
(`state=2`) и проверяет:

- `struct Pair { a: u16; b: u16; }`, массив структур, копирование;
- `static MATRIX: i32[2][3]`, вложенные массивы, динамический индекс;
- `@size_of(MATRIX) == 24`, `@addr_of(MATRIX[0][0])`, `@addr_of(PAIRS[0].b)`;
- `switch` с `u32`-метками и `_`;
- `@read_volatile_u32(0x08040000)` с предзагруженным словом;
- runtime error 10 при выходе индекса за границы (отдельные тесты).

Ограничения языка, важные для порта:

- нет сырых указателей, `malloc`, указателей на функции;
- адрес — только `@addr_of(lvalue)`, абсолютное чтение — `@read_volatile_*`;
- `const` не имеет storage и не адресуется; для таблиц с адресом нужен `static`;
- `@size_of` принимает только lvalue;
- массивы и структуры копируются по значению; большие структуры передавать
  через `ref`/`mref`, иначе стек и копирование;
- `switch` без fallthrough, метки — const-expr; для `u8` нужен `1u8`;
- enum — один байт; нет строк и стандартной библиотеки.

## 5. Конвейер ассетов

`examples/doom/tools/` (Python stdlib, без зависимостей):

1. `wad.py` — чтение WAD, карт, текстур; проверка границ.
2. `textures.py` — композиция wall patches из `TEXTURE1/2` + `PNAMES`;
   flats; спрайты; палитра; 1-bit Atkinson.
3. `map.py` — THINGS/LINEDEFS/SIDEDEFS/VERTEXES/SEGS/SSECTORS/NODES/SECTORS;
   классификация specials; проверка ссылок.
4. `build.py` — `doom_assets.bin` + `manifest.json` + `report.md`.

Формат: little-endian, фиксированные смещения, индексы 16/32 бита, без
указателей. Текстуры с прозрачными пикселями (`BRNBIGC/L/R`) несут 1-bit
coverage mask сразу после color plane; flag bit 0 в texture entry. Sky1 тоже
получил маску (4 КиБ), хотя она полностью непрозрачна; это резерв бюджета. Внешние ассеты неизменяемы; изменяемое состояние (двери, лифты,
switch, picked items) — отдельные RAM-массивы.

## 6. Рендерер

- Back-to-front обход оригинального BSP: nodes → subsectors → segs.
- Для каждого seg: near/far plane clip, projected top/bottom, wall texture
  column, flat spans; z-buffer `u16[8192]` (128×64) для спрайтов и границ.
- 16.16 fixed point, `FOCAL=52`; `CENTER_X=64`, `CENTER_Y=32`, `viewz=floor+41`.
- Sky — отдельный слой; горизонт и потолки без texture-mapped плоскостей
  (как Doom8088), полы — flat color/light level; это ограничение записано.
- Освещение: sector light + distance falloff; стиль H — 5 плоских тонов,
  контраст 20/16 и глубинные полосы стен; без colormap и Atkinson-порога.
- Спрайты: billboard, clip по z-buffer, 1-bit маски.
- HUD: 8-пиксельная полоса внизу кадра, шрифт 5×7, не 32-пиксельный status bar.

## 7. Данные карт

Проверенные counts (`wad.py`, реальный WAD):

| | E1M1 | E1M2 |
|---|---:|---:|
| things | 138 | 262 |
| linedefs | 475 | 1033 |
| sidedefs | 648 | 1323 |
| vertexes | 467 | 942 |
| segs | 732 | 1463 |
| ssectors | 237 | 448 |
| nodes | 236 | 447 |
| sectors | 85 | 200 |

Specials E1M1: linedef `0,1,11,36,48,88`; sector tags `1,2`; sector specials `1,7,8,9,12`.
E1M2: linedef `0,1,9,11,28,31,46,62,88,103`; sector tags `1,4,5,6,7,8,10,11,12,13,999`; sector specials `1,2,3,7,8,9,12,13`.
E1M1/E1M2 содержат shotgun, chaingun, rocket launcher, plasma; единственный ключ —
type 13 (red keycard) в E1M2; `2046/2048/2049` — это ammo box (rockets/bullets/shells),
не ключи; бочки `2035`; monsters `3004/9/3001`.

## 8. QEMU и тесты

- `qemu_probe.py`: BIN загружается в `0x00000000` (векторы) и `0x20000000`
  (исполнение), состояние читается через QMP `xp`; есть `--load ADDR:PATH`,
  `--expect ADDR:VALUE` и `--dump ADDR:SIZE:PATH` (`pmemsave`).
- `tests/test_probe.sh` — M0 gate; `tests/test_wad.py` — 7 тестов;
  `tests/test_assets_qemu.sh` — M2 asset reader; `tests/test_runtime.sh` —
  QEMU/host frame equality.
- CCM раскладка: tape `0x10000000`, frame `0x10008000` (1024 B), state
  `0x10008400`, error `0x10008404`, ticks `0x10008408`. Вся область умещается
  в 64 КиБ CCM; адреса `0x10010000`/`0x10020000` из раннего плана были за
  пределом CCM и исправлены.
- M2 runtime:
  - `asset.luch` — volatile-чтение заголовка/таблиц/карт; проверка magic,
    version, counts, границ; map entry: id u16, 9 counts u16, 9 offsets u32.
  - `fixed.luch` — 1024-entry sin 8.8 (2 КиБ), `FOCAL=52`, `rotate` 16.16,
    `project`, clamp/abs/min/max. Угол — 4096 единиц на оборот.
  - `map.luch` — `MapView`, `Thing/Line/Side/Sector/Seg/SubSector/Node`,
    `SectorState[200]`, bitset использованных линий, scroll offsets,
    blockmap accessors. Форматы: thing 10 B, line 14 B, side **12 B**
    (не 30), vertex 4 B, seg 12 B, subsector 4 B, node 28 B, sector 12 B.
    Массивы в asset image выровнены по 4 B, поэтому нельзя вычислять
    offsets сложением; берутся 9 offsets из map table.
  - `platform_qemu.luch` — tape/frame/state/error/ticks по фиксированным
    адресам; `debug.luch` — wireframe карты; `host/harness.c` — mmap ассетов
    по `0x08040000` и CCM по `0x10000000`, вызов `luch_run`, дамп 1024 B.
  - Проверено: QEMU (assets через `-device loader`) и host дают
    **побайтово одинаковый кадр** E1M1 wireframe (1188 включённых пикселей);
    `map.select` проверяет обе карты (E1M1 475 линий/467 вершин,
    E1M2 1033/942). `test_assets_qemu.sh` и `test_runtime.sh` зелёные.
- M3: Python reference renderer сравнивается с framebuffer QEMU пиксель-в-пиксель.
- M6: scripted walkthrough E1M1/E1M2, exit-событие в state.

## 9. Риски

- QEMU не моделирует I2C/GPIO/DMA/flash-контроллер; реальный дисплей и
  тайминги проверяются только на стенде.
- 400 кГц — 23 мс/кадр; при 10–24 fps бюджет кадра 42–100 мс, рендер
  должен укладываться в ~20–75 мс.
- Полный BSP-рендерер на 128×64 тяжелее raycaster’ов; главный риск —
  вертикальные циклы стен и flats. Первый прототип — M3.
- Компилятор не имеет указателей; все структуры WAD нужно разложить в
  индексы и плоские массивы.
- `@addr_of`/`@size_of` проверены, но большие `static`-инициализаторы
  могут раздувать LLVM IR и время компиляции.
