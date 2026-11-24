# Doom на Luch: статус порта

Дата: 2026-11-24. Задача: issue #8. Ветка: `feature/doom-port`.
Владелец handoff: [2026-11-24-doom-port-handoff.md](2026-11-24-doom-port-handoff.md).
Референсы: [2026-11-24-doom-port-references.md](2026-11-24-doom-port-references.md),
факты с источниками: `knowledge-base/doom-port-on-256-kb-mcu/findings.md`.

## 1. Где мы

| Веха | Состояние |
|---|---|
| M0: контракт платформы, формат кадра, E1M1, WAD-план, бюджет, матрица референсов | **принят**, gate-reviewer PASS (2026-11-24) |
| M1: QEMU boot → `main` → выход, образ ≤128 KiB | **принят**, gate-reviewer PASS (2026-11-24) |
| M2: рендер E1M1 в 128x64 1-bit, PBM/PNG + hash | **принят**, gate-reviewer PASS (2026-11-24) |
| M3: ввод, движение, коллизии, demo-ticks | **принят**, gate-reviewer PASS (2026-11-24) |
| M4: пистолет, зомби, урон → смерть, demo-assertion | **принят**, gate-reviewer PASS (2026-11-24) |
| M5: сборка F427, карта памяти, числовой бюджет | **принят**, gate-reviewer PASS (2026-11-24) |
| M6: приёмка на железе | отложена, M1–M5 не блокирует |
| E1: единый контроллер (движение, поворот, стрейф, бег, use, переключение) | **принят**, gate-reviewer PASS (2026-11-24) |
| E2: HUD, pickups, дробовик и пулемёт | **принят**, gate-reviewer PASS (2026-11-24) |
| E3: chase-враг, дверь/лифт, exit | **принят**, gate-reviewer PASS (2026-11-24) |
| E4: armor, damage flash, keycard, charger, intermission | **принят**, gate-reviewer PASS (2026-11-24) |

Игровой код в M0 не пишется. Формат кадра, WAD-структуры и внутренние интерфейсы,
зафиксированные здесь, меняются только с явной записью в разделе «Журнал».

## 2. Контракт платформы

### 2.1 QEMU-профиль (`--profile qemu`)

- Машина: `qemu-system-arm -M netduinoplus2` — STM32F405, не F427.
- Flash: 1 MiB @ `0x08000000` (в QEMU не используется: образ исполняется из RAM).
- SRAM: 128 KiB @ `0x20000000`–`0x2001FFFF`. Карта — `compiler/runtime/qemu.ld`:
  `RAM (xrw) : ORIGIN = 0x20000000, LENGTH = 128K`.
- CCM: 64 KiB @ `0x10000000`–`0x1000FFFF` (модель SoC), отдельная область,
  линкером не используется.
- Загрузка: один и тот же `.bin` грузится дважды — по `0x00000000` (начальные
  SP/PC) и по `0x20000000` (исполнение), через `-device loader,...,force-raw=on`.
- `__image_start` = начало `.isr_vector` (`0x20000000`), `_estack = 0x20020000`,
  `__image_end` = конец образа, `_ebss` = конец `.bss`.
- Инвариант линкера: `ASSERT(_ebss <= _estack - 0x800)` — не менее 2 KiB под стек.
- Периферия QEMU: RCC читается как 0, `DWT->CYCCNT` не тикает, `GPIOx->IDR`
  всегда 0, watchdog не смоделирован. I2C/клавиатура/дисплей отсутствуют.
  `netduinoplus2` — F405, поэтому в QEMU нет гарантий по F427-специфичным
  регистрам; проверять их можно только сборкой (`flash`), не запуском.

### 2.2 F427 build-профиль (`--profile flash`)

- Цель: STM32F427VIT6, 2 MiB flash, 192 KiB SRAM, 64 KiB CCM.
- Flash: 2 MiB @ `0x08000000`. Карта — `compiler/runtime/flash.ld`:
  `FLASH (rx) : ORIGIN = 0x08000000, LENGTH = 2048K`,
  `RAM (xrw) : ORIGIN = 0x20000000, LENGTH = 192K`, `_estack = 0x20030000`.
- `.data` хранится в flash (`AT>FLASH`) и копируется startup'ом в RAM;
  `__image_end = LOADADDR(.data) + SIZEOF(.data)`.
- Тот же инвариант: `ASSERT(_ebss <= _estack - 0x800)`.
- CCM: `0x10000000`–`0x1000FFFF`, CPU-only, DMA её не видит. В `flash.ld`
  области CCM **нет**; секций в CCM нет; бюджет CCM = 0 B. Чтобы положить
  данные в CCM, нужна новая секция в линкере и способ её выбрать из языка;
  в M1–M5 это не планируется.
- Тактирование: startup и runtime PLL не настраивают — после сброса HSI 16 МГц.
  168 МГц требуют явной настройки PLL (проверено в
  `specs/2026-10-29-standalone-f427.md`, ADR-0004); это работа M6, не M1–M5.
- Профиль только собирает: ELF/BIN/map, без запуска и без проверки периферии.
- Замер M5 (2026-11-24): `.isr_vector` 428 @ `0x08000000`, `.text` 7792,
  `.data` 12 980 (LMA во flash, VMA `0x20000000`), `.bss` 1568;
  `__image_end = 0x080052D4` → flash-образ 21 204 B; `_ebss = 0x200038E0`
  → SRAM 14 560 B + стек 182 048 B до `0x20030000`; CCM 0 B. Map:
  `doom-flash.map` (генерируется `ld.lld -Map`).

### 2.3 Что считается QEMU runtime, а что — только build

| Утверждение | Чем подтверждается |
|---|---|
| Программа грузится, стартует, доходит до `main`, выходит/падает по контракту | QEMU: `luch_program_state` = 1/2/3/4 через QMP |
| Логика игры, рендер, ввод (scripted), demo-ticks | QEMU + артефакты кадра |
| Размер образа и запас SRAM | ELF: `llvm-size`, `llvm-nm`, линкерные ASSERT |
| F427: адреса, flash-образ, карта памяти, лимиты | Только сборка `--profile flash`; запуск на железе — M6 |
| Периферия F427 (OLED I2C, клавиатура, PLL, DWT) | Не проверяется в M1–M5; источник фактов — `specs/2026-10-29-standalone-f427.md`, статус «не проверено на железе в этой задаче» |

### 2.4 Периферия, которую порт не трогает в M1–M5

QEMU-путь не обращается к MMIO периферии: ни RCC, ни I2C, ни GPIO, ни DWT.
Задержки — по счётчику тиков, не по `DWT->CYCCNT` (в QEMU он 0 → вечный цикл).
Ввод в QEMU — скомпилированная таблица (scripted); драйвер клавиатуры
компилируется, но в QEMU-путь не входит (константа `DEMO_INPUT`).
Дисплей в QEMU — только RAM-кадр; flush в I2C вызывается лишь на железе (M6).

Проверенные адреса для M6 (из `specs/2026-10-29-standalone-f427.md`):
OLED SSD1306 128x64 на I2C1, 7-bit `0x3C` (запись `0x78`), reset через
PCA9538 `0x70` P0 (active low); клавиатура 3x4 через PCA9538 `0x71`
(строки P0–P3, столбцы P4–P6, active low); UART6 115200; RTC `0x6F`;
IMU `0x6A`/`0x1C`; полный кадр 1024 B пишется 23 мс @400 кГц, 94 мс @100 кГц.

### 2.5 Формат кадра (фиксируется в M0)

- 1024 B, 8 страниц по 128 столбцов, как в SSD1306 horizontal addressing.
- Пиксель `(x, y)`, `x ∈ [0,127]`, `y ∈ [0,63]`:
  `FRAME[(y >> 3) * 128 + x]`, бит `1 << (y & 7)`; бит 0 — верхний пиксель
  страницы. Это же соглашение уже используется в
  `compiler/examples/tetris/display.luch`.
- 1 = светлый пиксель (OLED lit).
- PBM: binary `P4`, 128x64; по стандарту PBM 1 = чёрный, поэтому lit-пиксели
  пишутся как 0 (уточнение 2026-11-24, журнал). PNG — производный от кадра,
  белый = lit, только для просмотра. Авторитетен PBM; sha256 считается по PBM.
- Артефакты: `compiler/examples/doom/artifacts/<scenario>.pbm`,
  `<scenario>.png`, `<scenario>.pbm.sha256` (`sha256sum`-формат).

## 3. Точные команды

Все команды — из корня репозитория, если не указан `cd`.

### 3.1 Сборка компилятора и полный набор тестов

```bash
cd compiler
export LUCH_LLVM_BIN=/usr/bin LUCH_QEMU=/usr/bin/qemu-system-arm
sh ./mvnw -ntp clean verify
```

`./mvnw` в этом checkout не исполняемый (mode 644), поэтому `sh ./mvnw`;
это же указано в `compiler/README.md`. Без `LUCH_LLVM_BIN`/`LUCH_QEMU`
часть тестов пропускается (70 skipped), поэтому переменные обязательны.
Ожидаемо: `Tests run: 272, Failures: 0, Errors: 0, Skipped: 0`, BUILD SUCCESS.

### 3.2 Сборка demo (M1+)

```bash
cd compiler
java -Xmx2g -jar target/compiler-0.1.0-SNAPSHOT.jar \
  examples/doom/main.luch --profile qemu --llvm-bin /usr/bin \
  -o target/doom/doom-qemu.bin
```

Появляются `target/doom/doom-qemu.bin` и `target/doom/doom-qemu.elf`.
`-Xmx2g` обязателен: большие типизированные таблицы разворачиваются в
текстовые константы LLVM.

### 3.3 Запуск QEMU

Каноническая проверка (тот же механизм, что в тестах компилятора):

```bash
cd compiler
python3 runtime/tests/qemu_probe.py --qemu /usr/bin/qemu-system-arm \
  --bin target/doom/doom-qemu.bin --elf target/doom/doom-qemu.elf --state 2
```

Ручной эквивалент:

```bash
qemu-system-arm -M netduinoplus2 -display none -serial none -monitor none \
  -qmp unix:/tmp/doom-qmp.sock,server=on,wait=off \
  -device loader,file=target/doom/doom-qemu.bin,addr=0x00000000,force-raw=on \
  -device loader,file=target/doom/doom-qemu.bin,addr=0x20000000,force-raw=on
```

M2+: `demo_check` сам поднимает QEMU, читает символы через QMP, снимает кадр,
сравнивает hash и печатает PASS/FAIL (CLI зафиксирован в 3.6).

С M5 компилятор всегда пишет `ld.lld -Map` рядом с ELF/BIN:
`<output>.elf`, `<output>.bin`, `<output>.map` (для обоих профилей;
map — диагностический артефакт, на образ не влияет).

### 3.4 Проверки размера (QEMU)

```bash
cd compiler
elf=target/doom/doom-qemu.elf
llvm-size -A "$elf"
llvm-nm --print-size --defined-only "$elf" |
  grep -E ' (__image_start|__image_end|_sdata|_edata|_sbss|_ebss|_estack)$'
```

Механическая проверка (те же символы, арифметика + assert):

```bash
python3 - "$elf" 131072 0x20000000 <<'PY'
import subprocess, sys
elf, limit, base = sys.argv[1], int(sys.argv[2]), int(sys.argv[3], 0)
out = subprocess.run(["llvm-nm", "--print-size", "--defined-only", elf],
                     capture_output=True, text=True, check=True).stdout
sym = {l.split()[-1]: int(l.split()[0], 16)
       for l in out.splitlines() if len(l.split()) >= 3}
image = sym["__image_end"] - sym["__image_start"]
sram = sym["_ebss"] - base          # image + padding + .bss
stack = sym["_estack"] - sym["_ebss"]
print(f"image={image} B sram_high_water={sram} B stack_headroom={stack} B")
assert image <= limit and sram + 2048 <= limit and stack >= 2048
PY
```

### 3.5 Сборка F427 и проверки размера

```bash
cd compiler
java -Xmx2g -jar target/compiler-0.1.0-SNAPSHOT.jar \
  examples/doom/main.luch --profile flash --llvm-bin /usr/bin \
  -o target/doom/doom-flash.bin
elf=target/doom/doom-flash.elf
llvm-size -A "$elf"
llvm-nm --print-size --defined-only "$elf" |
  grep -E ' (__image_start|__image_end|_sdata|_edata|_sbss|_ebss|_estack)$'
python3 - "$elf" 2097152 0x08000000 <<'PY'
import subprocess, sys
elf, limit, base = sys.argv[1], int(sys.argv[2]), int(sys.argv[3], 0)
out = subprocess.run(["llvm-nm", "--print-size", "--defined-only", elf],
                     capture_output=True, text=True, check=True).stdout
sym = {l.split()[-1]: int(l.split()[0], 16)
       for l in out.splitlines() if len(l.split()) >= 3}
image = sym["__image_end"] - base
sram = sym["_ebss"] - 0x20000000
stack = sym["_estack"] - sym["_ebss"]
print(f"flash_image={image} B sram={sram} B stack_headroom={stack} B")
assert image <= limit and sram + 2048 <= 196608 and stack >= 2048
PY
llvm-readelf -S "$elf" | grep -E '1000[0-9a-f]{4}' && echo "FAIL: CCM section" || echo "CCM: 0 B"
```

### 3.6 Артефакты кадра (M2+)

```bash
cd compiler
python3 examples/doom/tools/demo_check.py --qemu /usr/bin/qemu-system-arm \
  --bin target/doom/doom-qemu.bin --elf target/doom/doom-qemu.elf \
  --pbm examples/doom/artifacts/e1m1-static.pbm \
  --png examples/doom/artifacts/e1m1-static.png \
  --expect-state 2 --expect-tick 210
sha256sum examples/doom/artifacts/e1m1-static.pbm \
  | tee examples/doom/artifacts/e1m1-static.pbm.sha256
```

Каталоги: исходники `compiler/examples/doom/`, сборка `compiler/target/doom/`,
артефакты `compiler/examples/doom/artifacts/`. `demo_check.py` — контракт
M1–M2, скрипта пока нет; `qemu_probe.py` уже существует и проверен.

## 4. Бюджет

### 4.1 Определения

- **Загрузочный образ** = `__image_end - __image_start`. Включает
  `.isr_vector + .text + .rodata + .data` и выравнивающий padding между
  секциями. `.rodata` в текущих ELF не появляется (константные пулы LLVM
  лежат внутри `.text`), но формула её учитывает, если секция возникнет.
  Сумма `llvm-size` может быть меньше образа на ≤15 B padding'а — это
  ожидаемо, авторитетен `__image_end - __image_start`.
- **SRAM high-water** = `_ebss - 0x20000000` (flash) или
  `_ebss - 0x20000000` (qemu, где образ тоже в RAM). Это `.data + padding +
  .bss` (flash) либо `образ + .bss` (qemu) — то есть всё, что занято ниже стека.
- **Стек** = `_estack - _ebss`; линкер гарантирует ≥2 KiB.
- **Heap** = 0 B: в языке и runtime нет динамического выделения.
- **CCM** = сумма секций в `0x10000000`–`0x1000FFFF`; сейчас 0 B.

### 4.2 Лимиты и проверка

| Профиль | Flash | SRAM (без стека) | Стек | CCM |
|---|---|---|---|---|
| QEMU | не ограничивает (образ в RAM) | `_ebss - 0x20000000` | ≥2048 B, `_estack - _ebss` | 0 / 64 KiB отдельно |
| QEMU, гейт | образ `__image_end - 0x20000000` ≤ 131072 B | `_ebss - 0x20000000 + 2048 ≤ 131072` — эквивалент ASSERT `_ebss ≤ _estack - 0x800` | ≥2048 B | 0 |
| F427 | `__image_end - 0x08000000` ≤ 2097152 B | `_ebss - 0x20000000 + 2048 ≤ 196608` | ≥2048 B | < 65536 B |

Гейт выполняется командами 3.4/3.5; в M5 к ним добавляется проверка, что
в CCM нет ни одной allocatable-секции.

### 4.3 Замеренные базы (2026-11-24, LLVM 23.1.5)

| Программа | Профиль | `.isr_vector` | `.text` | `.data` | `.bss` | Образ | Комментарий |
|---|---|---|---|---|---|---|---|
| `examples/main.luch` | qemu | 392 | 352 | 0 | 12 | 744 B | smoke, state=2 |
| `examples/main.luch` | flash | 428 | 352 | 0 | 12 | 780 B | |
| `examples/tetris` | qemu | 392 | 7884 | 52 | 1276 | — | FRAME 1024 B в `.bss` |
| `examples/tetris` | flash | 428 | 7884 | 52 | 1276 | 8372 B | сумма секций 8364 B + 8 B padding |
| probe `static S[6000]` | qemu | — | 332 | 36000 | 16 | 36736 B | 6000×6 B, сборка 1.4 s |
| `examples/doom/main.luch` (M1) | qemu | 392 | 316 | 0 | 1040 | 708 B | `.bss` = кадр 1024 + `doom_tick` 4 + 12 B runtime; `doom_demo_status` не записан и удалён DCE, появится в M4; SRAM 1760 B, стек 129 312 B |
| `examples/doom/main.luch` (M2) | qemu | 392 | 3100 | 12736 | 1552 | 16240 B | `.data` = VERTEXES 1868 + LINES 6650 + SIDES 1296 + SECTORS 850 + SIN 2048 + padding; SRAM high-water 17 792 B, стек 113 280 B; SEGS/SSECTORS/NODES/THINGS не используются и срезаны `--gc-sections` |
| `examples/doom/main.luch` (M3) | qemu | 392 | 4944 | 12948 | 1564 | 18292 B | `+ SCRIPT 210 B`; движение/коллизии +1.8 KiB кода; SRAM high-water 19 868 B, стек 111 204 B |
| `examples/doom/main.luch` (M4) | qemu | 392 | 7792 | 12980 | 1568 | 21172 B | `+ HP/ammo/dead/next_shot (20 B) + padding`; LOS, hit-scan, спрайты, пистолет; SRAM high-water 22 752 B, стек 108 320 B |
| `examples/doom/main.luch` (M5) | flash | 428 | 7792 | 12980 | 1568 | 21204 B | LMA `.data` во flash; SRAM 14 560 B + стек 182 048 B; CCM 0; `doom-flash.map` 18 382 B |

Вывод для планирования: реалистичная игровая база — tetris (~8 KiB кода),
значит бюджет движка при 128 KiB SRAM ≈ 100+ KiB с запасом; 30 KiB
геометрии E1M1 в `.data` компилируются за секунды и попадают в RAM точно.
Лимит 128 KiB — это фактически лимит SRAM (код исполняется из неё), а не
лимит «flash» QEMU.

### 4.4 Ресурсный план (уточняется в M1–M2)

- Геометрия E1M1: сгенерированный исходник — 29 KiB таблиц (8 lump'ов);
  M2 использует VERTEXES/LINES/SIDES/SECTORS/SIN = 12 712 B в `.data`.
  SEGS/SSECTORS/NODES/THINGS срезаны `--gc-sections`, пока код их не читает.
- Кадр: 1024 B `.bss`; z-buffer 128×i32 = 512 B.
- Таблица синусов: `static i16[1024]` = 2 KiB (заменяет vanilla `finesine`,
  который занимает 40 KiB).
- Игрок/мобы/оружие: 5 слов состояния (HP игрока/зомби, флаг смерти,
  ammo, next_shot) = 20 B; спрайты и hit-scan — код, не таблицы.
- M3: `.data` 12 948 B (+210 B script), `.bss` 1 564 B, стек — запас 111 204 B.
- M4: `.data` 12 980 B, `.text` 7 792 B, SRAM high-water 22 752 B, стек —
  запас 108 320 B; flash-профиль 21 204 B / SRAM 14 560 B / стек 182 048 B.
  Рекурсивного BSP-обхода нет, запас остаётся большим.

## 5. WAD subset plan для E1M1

Вход: shareware `DOOM1.WAD` (4 196 020 B; не в репозитории) или любой WAD
с картой `E1M1`. Полный WAD никогда не грузится в цель и не коммитится.

Инструмент: `compiler/examples/doom/tools/wad_subset.py`, только stdlib.

```bash
python3 compiler/examples/doom/tools/wad_subset.py \
  --wad /path/to/DOOM1.WAD --map E1M1 \
  --out compiler/examples/doom/generated/e1m1.luch \
  --manifest compiler/examples/doom/generated/e1m1.manifest.json
```

Шаги:

1. Прочитать 12-байтный заголовок (`IWAD`/`PWAD`, count, dir offset) и
   directory; найти маркер `E1M1` и следующие за ним lumps.
2. Разобрать little-endian записи с проверкой границ и кратности размеру
   записи; неизвестный/битый lump — ошибка с именем и смещением, не пропуск.
3. Отфильтровать `THINGS`: оставить только type 1 (player start) и 3004
   (zombieman); остальные выбросить (не ошибка, счётчик в отчёте).
4. Сгенерировать один `static` массив на тип записи — плоские структуры без
   указателей, индексы `u16`, углы — `u16` BAM, координаты — `i16` map units:

| WAD lump | Поля, которые сохраняются | Байт/запись |
|---|---|---|
| `VERTEXES` | x, y (`i16`) | 4 |
| `LINEDEFS` | v1, v2, flags, special, tag (`u16`/`i16`), sidenum[2] | 14 |
| `SIDEDEFS` | только `sector` (`u16`); имена текстур/offsets выброшены | 2 |
| `SECTORS` | floorheight, ceilingheight, lightlevel, special, tag (`i16`); имена flat'ов выброшены | 10 |
| `SEGS` | v1, v2, angle, linedef, side, offset | 12 |
| `SSECTORS` | numsegs, firstseg | 4 |
| `NODES` | bbox[2], children[2] | 28 |
| `THINGS` | x, y, angle, type, flags (после фильтра) | 10 |

5. `BLOCKMAP` и `REJECT` не эмитятся: коллизии — линейный перебор linedefs,
   LOS зомби — пересечение отрезков. `TEXTURE1`, `PNAMES`, `SIDEDEF`-текстуры,
   `COLORMAP`, спрайты, звуки, `PLAYPAL` — не читаются вообще.
6. Детерминизм: порядок записей — порядок WAD; никаких множеств/словарей в
   выводе; повторный запуск на тех же байтах даёт побайтно тот же `.luch`.
7. Отчёт/манифест: sha256 WAD, имя карты, counts по каждому lump, байты на
   запись, версия инструмента, sha256 выхода.

Что коммитится: `e1m1.luch` (данные уровня) и `e1m1.manifest.json`.
Сам WAD не коммитится: он не нужен для сборки, а манифест фиксирует
provenance.

M2 факт (2026-11-24): WAD sha256 `1d7d43be…26cac771`; counts — VERTEXES 467,
LINEDEFS 475, SIDEDEFS 648, SECTORS 85, SEGS 732, SSECTORS 237, NODES 236,
THINGS 138 (оставлено 10: type 1 и 3004); `e1m1.luch` 166 041 B,
sha256 `4a50ae63…090970`; повторная генерация даёт побайтно тот же файл.

Ограничения подмножества (фиксируются): без высот пола в коллизиях (пол
считается проходимым, высоты — только для отрисовки), без sliding по стене,
без `BLOCKMAP`-ускорения, без прозрачных midtexture, без неба.

## 6. Матрица референсов

Vanilla-семантика сверяется по Chocolate Doom/PrBoom (`linuxdoom-1.10`),
код порта пишется заново; совпадение поведения не означает совпадение кода.

| Doom-поведение | Источник | Где проверяется | Что упрощено |
|---|---|---|---|
| Загрузка карты, E1M1 | `p_setup.c` `P_SetupLevel`, WAD directory | `wad_subset.py`: counts/sha256/манифест; M2 рендер | только 8 геометрических lumps; без текстур, flat'ов, `BLOCKMAP`, `REJECT` |
| BSP-обход и отсечение | `r_bsp.c` `R_RenderBSPNode`, `r_segs.c` | M2: кадр из player start | линейный обход linedefs с z-buffer вместо BSP; `NODES`/`SSECTORS`/`SEGS` сгенерированы, но код их не читает; без спрайтового клиппинга, неба, midtexture |
| Полы/потолки | `r_plane.c` `R_DrawPlanes` | M2: PBM, число lit-пикселей и колонки | фиксированный дизеринг 25%/12.5%, `lightlevel` не используется; без visplane-слияния и текстур |
| Движение игрока | `p_user.c` `P_MovePlayer`, `P_Thrust` | M3: scripted ticks, позиция | 4 map units/tick без 16.16 thrust, bob/mouse/вертикального прицела; шаг по одному вектору |
| Коллизии со стенами | `p_map.c` `P_TryMove`, `P_CheckPosition` | M3: упор в стену | линейный перебор linedefs, без `BLOCKMAP`, без sliding |
| FixedMul / FixedDiv | `m_fixed.c` | M3: Q14-тригонометрия в рендере и движении | общего FixedMul/FixedDiv нет: multiply в i32 и `>> 14`; i64 не понадобился |
| Пистолет | `p_pspr.c` `A_FirePistol`, `p_map.c` `P_LineAttack` | M4: scripted shot, HP зомби | луч в центр, фиксированный урон 10, без spread/вспышки/перезарядки |
| Зомби | `p_enemy.c` `A_Look`/`A_Chase`/`A_PosAttack`, `info.c` | M4: цель HP 20 → dead, стрелок бьёт игрока | два моба без AI-состояний: скриптовый target и стрелок с каденцией 20 тиков; LOS строгим пересечением отрезков; без звуков/infighting/pain/анимаций |
| Урон и смерть | `p_inter.c` `P_DamageMobj`, `p_mobj.c` `P_KillMobj` | M4: player HP → 0, `demo_status=2` | фиксированные 10 (пистолет) и 15 (макс. бросок posattack); без брони, thrust, gibs, respawn; после смерти ввод игнорируется, рендер идёт до 210 |
| Tic loop | `d_loop.c` `TryRunTics`, `i_video.c` | M3: ровно 210 ticks на сценарий | только логические тики; в QEMU нет wall-clock пейсинга |
| Кадр/дисплей | `i_video.c`, SSD1306 datasheet, tetris `display.luch` | PBM/PNG + sha256 + структурные проверки | 1-bit 128x64, без палитры; дизеринг — опция, фиксируется в M2 |
| HUD, меню, automap, intermission | `st_stuff.c`, `m_menu.c`, `am_map.c` | отсутствуют | вырезаны (non-goals) |
| Звук, сейвы, PWAD, сеть | non-goals handoff | отсутствуют | вырезаны |

Пиксельное совпадение с PC Doom не заявляется: проверяются структура кадра,
детерминированный hash и игровые инварианты.

## 7. Gate checklist

Общее для всех вех: ветка `feature/doom-port`; `git status` чист после
коммита; `docs/` не изменён; push не сделан; `review` только через
gate-reviewer; PASS предыдущей вехи записан в этом файле.

### M0 — этот документ

Состояние на 2026-11-24: **принят**, gate-reviewer PASS (раздел 8).
Все пункты ниже подтверждены ревьюером; M1 не начата по указанию владельца.

- [x] Все разделы 2–8 заполнены; числа совпадают с `specs/2026-10-29-standalone-f427.md`
      и `compiler/runtime/*.ld` (RAM 128K/192K, `_estack`, ASSERT 2 KiB, CCM 64 KiB).
- [x] Команды 3.1 воспроизводятся: 271 test, 0 failures/errors/skips, BUILD SUCCESS.
- [x] QEMU smoke воспроизводится: `qemu_probe --state 2` → PASS.
- [x] Бюджет использует реальные символы; формулы 4.1–4.2 сходятся с замерами 4.3.
- [x] WAD-план: только E1M1/8 lumps, без полного WAD в цели, без указателей.
- [x] Матрица референсов: у каждой строки есть источник, проверка и упрощение.
- [x] gate-reviewer: модель `muse-spark-1.3-contributor:max`, tools
      `read/grep/glob/lsp/bash`, нет `write`/`edit`, формат PASS/FAIL/BLOCKED.
- [x] Нет игрового кода (`examples/doom/main.luch` и модулей нет); нет изменений в `docs/`.
- [x] Артефакты M0 закоммичены; вердикт gate-reviewer — PASS.

### M1 — QEMU boot / main / exit

- [x] Сборка 3.2 проходит; `doom-qemu.elf` существует.
- [x] `qemu_probe --state 2` проходит; ошибок 20/21 нет.
- [x] Гейт 3.4: `_ebss - 0x20000000 + 2048 ≤ 131072`; `__image_end - 0x20000000 ≤ 131072`.
- [x] В коде есть точка входа и выход в runtime, нет заглушек «TODO/panic».
- [x] gate-reviewer PASS.

### M2 — рендер E1M1

- [x] `wad_subset.py` строит `e1m1.luch` + манифест; повторный запуск даёт тот же sha256.
- [x] `demo_check` снимает кадр: PBM 128x64 P4, PNG рядом, sha256 в `.sha256`.
- [x] Структурные инварианты: >2000 lit-пикселей, стены/пол/потолок различаются
      по колонкам, кадр не пустой и не весь залит (3040 lit, 40 wall-колонок).
- [x] `--expect-state 2`; гейт 3.4; геометрия не читает WAD в рантайме.
- [x] gate-reviewer PASS.

### M3 — ввод, движение, коллизии

- [x] Scripted-таблица даёт ровно 210 тиков; `luch.static.doom_tick = 210`.
- [x] Позиция игрока проходит коридор и упирается в стену; проверка в `demo_check`
      (`doom_px=1056`, `doom_py=-2896`, `doom_blocked=1`).
- [x] `DEMO_INPUT` не пускает I2C/GPIO/DWT в QEMU-путь (проверка по map/коду:
      нет `0x400xxxxx`, нет символов `bus`/`keypad`).
- [x] Кадр изменился относительно M2, hash записан (`50ff9a2f…`).
- [x] gate-reviewer PASS.

### M4 — пистолет, зомби, урон, смерть

- [x] Scripted-выстрел уменьшает HP зомби до 0; зомби переходит в dead.
- [x] Ответный урон уменьшает HP игрока до 0; сценарий завершается
      `luch.static.doom_demo_status = 2`.
- [x] Нет скрытых заглушек в цепочке boot→loop→render→input→damage→death.
- [x] Гейт 3.4; размеры записаны в этом файле.
- [x] gate-reviewer PASS.

### M5 — F427 build

- [x] Сборка 3.5 проходит; `doom-flash.elf/.bin/.map` существуют.
- [x] Flash-образ ≤2 MiB, SRAM ≤192 KiB (с 2 KiB стека), CCM 0 < 64 KiB.
- [x] Карта памяти и цифры записаны в этом файле; QEMU-гейт M4 всё ещё проходит.
- [x] Явно записано, что запуск на железе не выполнялся.
- [x] gate-reviewer PASS.

### M6 — железо

Отдельная приёмка, не блокирует M1–M5 и не принимается по PASS gate-reviewer
без физической платы. Все утверждения о железе до неё — «не проверено».

## 8. Проверка gate-reviewer

Файл: `.omp/agents/gate-reviewer.md` (локальный, `.omp/` в `.gitignore`).

| Свойство | Значение |
|---|---|
| Агент существует | да, виден в списке агентов task-инструмента |
| Модель | `opencode-go/muse-spark-1.3-contributor:max` |
| Инструменты | `read, grep, glob, lsp, bash` |
| `write`/`edit` | отсутствуют |
| `spawns` | `[]` — не делегирует |
| Формат вердикта | `VERDICT: PASS \| FAIL \| BLOCKED`, `GATE: M<N>`, `COMMANDS`, `EVIDENCE`, `FAILURES`, `RESIDUAL RISKS` |

Правила в промпте: не имеет права редактировать, коммитить и пушить; читает
handoff, этот статус и чеклист; проверяет ветку, diff, коммиты, отсутствие
изменений в `docs/` и отсутствие push; команды гейта запускает сам; проверяет
артефакты, бюджет, отсутствие заглушек и PASS предыдущих вех. PASS — только
если все критерии выполнены, иначе FAIL; BLOCKED — если проверить нельзя.

Прогоны 2026-11-24:

1. 04:23, `M0Gate` — **BLOCKED**: провайдер ответил
   `[opencode-go/muse-spark-1.3-contributor] 403 This model is not available in your country (type=RegionError)`.
   Вердикт не получен; это отказ провайдера, не дефект конфига.
2. 04:28, `M0GateRetry-2` (1m52s) — **PASS**. Ревьюер сам прогнал:
   `sh ./mvnw -ntp clean verify` (271 test, 0 failures/errors/skips,
   BUILD SUCCESS), собрал `examples/main.luch` в `/tmp/m0gate`,
   `qemu_probe.py --state 2` → `QEMU state=2`, сниппеты 3.4/3.5
   (qemu: image 744 B, SRAM 756 B, стек 130 316 B; flash: image 780 B,
   SRAM 12 B, стек 196 596 B; CCM 0 B), cross-check tetris
   `__image_end - __image_start = 8372 B`, `docs/` без изменений,
   `git branch -r --contains HEAD` пуст, игрового кода нет, конфиг
   совпадает с таблицей выше. `FAILURES: none`.

Остаточные риски из вердикта: проба `static S[6000]` не перезапускалась
(не критерий гейта); `.omp/` в `.gitignore`, поэтому конфиг ревьюера
читается только локально; QEMU (F405) ничего не доказывает про периферию
F427 — это M6.

Вердикт M0: **PASS**, гейт принят.

Прогоны M1 (2026-11-24):

1. `M1Gate` — пустой ответ модели, вердикта нет (сбой провайдера).
2. `M1GateRetry2` — ошибка провайдера `502 cannot resolve tunnel destination`;
   вердикта нет.
3. `M1GateRetry3` (2m57s) — **PASS**. Ревьюер сам прогнал `clean verify`
   (271 test, 0 failures/errors/skips, BUILD SUCCESS 33 s), собрал
   `examples/doom/main.luch`, получил `QEMU state=2`, бюджет
   image 708 B / SRAM 1760 B / стек 129 312 B, проверил реальный
   Reset_Handler → `luch_main` → state 2, отсутствие TODO/panic/stub,
   нулевые ссылки на 0x400xxxxx/0x1000xxxx и периферийные строки,
   `docs/` без изменений, `git branch -r --contains HEAD` пуст.
   `FAILURES: none`. Замечание ревьюера (не гейт): `doom_demo_status`
   в M1 не записывается и удаляется DCE; таблица 4.3 и журнал исправлены.

Вердикт M1: **PASS**, гейт принят.

Прогоны M2 (2026-11-24):

1. `M2Gate` (35 s) — ответ оборван на вызове инструмента, вердикта нет;
   это не FAIL, ревью перезапущен.
2. `M2GateRetry` (2m18s) — **PASS**. Независимо: пересборка 16 240 B,
   `QEMU state=2`, арифметика §3.4, `demo_check` с совпадением sha256,
   размеры PBM 1034 B / PNG CRCs, побайтовая регенерация `e1m1.luch`,
   счётчики манифеста, отсутствие MMIO-строк, M0/M1 без изменений,
   suite 271/0/0/0 (26.4 s). `FAILURES: none`.
   Остаточные риски: полярность PBM, NODES 20 B вместо 28 B, ключ
   `record_bytes` в манифесте, DCE `doom_demo_status`, F405 ≠ F427.
   Первые три исправлены до M3 (см. журнал); два последних — по плану.

Вердикт M2: **PASS**, гейт принят.

Прогоны M3 (2026-11-24):

1. `M3Gate` (2m42s) — **PASS**. Ревьюер сам: пересобрал образ 18 292 B,
   `QEMU state=2`, `demo_check` с `--expect doom_px=1056 doom_py=−2896
   doom_blocked=1` и совпадением PBM/PNG/sha256, проверил §3.4
   (image 18 292, SRAM 19 868, стек 111 204, CCM 0), SCRIPT 210 B,
   реальный цикл 210 тиков, движение 180×4 units, отсутствие телепорта,
   `demo_input` 210 записей, MMIO/SCS-аудит (нет 0x4000–0x5FFF, только
   VTOR/CPACR/BFSR), побайтовую регенерацию `e1m1.luch`, неизменность
   M2-артефактов, `docs/`, отсутствие push и suite 272/0/0/0.
   `FAILURES: none`. Остаточные риски: M2-гейт был принят позже записи
   M3-работ (книжный пропуск, не дефект); const-if оформлен без
   EXT-PORT-N (оптимизация генерации без нового синтаксиса/семантики;
   см. журнал); аппаратная ветка keypad — M6; F405 ≠ F427.

Вердикт M3: **PASS**, гейт принят.

Прогоны M4 (2026-11-24):

1. `M4Gate` (3m35s) — **PASS**. Независимо: пересборка qemu/flash,
   `QEMU state=2`, все 8 `--expect` (player_hp=0, zombie_hp=0, dead=1,
   status=2, blocked=1, ammo=48, px/py), побайтовое совпадение кадра и
   sha256 `7fdf470a…1d38`, §3.4/3.5 (21 172/22 752/108 320; flash
   21 204/14 560/182 048; CCM 0), SCRIPT 210 записей (fire только 60/70),
   собственная LOS-симуляция: слоты 20/40 false, первый true на 54,
   попадания 60…180 = 7×15, HP 100→0 ровно на 180; gun-прямоугольник
   12×14 очищен; suite 272/0/0/0 (24.9 s); `docs/`, push, M0–M3 без
   изменений. `FAILURES: none`. Замечание: две устаревшие неотмеченные
   строки в §7 M4 (и такая же в M2) — чекбоксы исправлены этим коммитом.

Вердикт M4: **PASS**, гейт принят.

Прогоны M5 (2026-11-24):

1. `M5Gate` (2m42s) — **PASS**. Независимо: flash-сборка в `/tmp/m5gate`
   (`doom-flash.elf/.bin/.map` = 151 952/21 204/18 382 B), map — настоящий
   `ld.lld` (`.isr_vector` 428 @ 0x08000000, `.data` LMA 0x08002020 /
   VMA 0x20000000, `__image_end` 0x080052D4, `_ebss` 0x200038E0,
   `_estack` 0x20030000), §3.5 verbatim (flash 21 204, SRAM 14 560,
   стек 182 048, CCM 0, assert 16 608 ≤ 196 608), QEMU-прогон M4 после
   изменения (21 172 B, все `--expect`, PBM/PNG побайтово и sha256
   `7fdf470a…1d38`), suite 272/0/0/0 (24.7 s), `docs/`, push, WAD,
   M0–M4 без изменений. `FAILURES: none`. Замечание: §11 «Расширения»
   не упоминал map-изменение — исправлено этим коммитом.

Вердикт M5: **PASS**, гейт принят.


## 9. Полномочия, остановки, блокеры

### Можно решать без пользователя

Внутренние представления (структуры, индексы, порядок таблиц), раскладка
файлов и инструментов, содержание demo-сценария и его ассертов, выбор
упрощений из матрицы, форма проверки бюджета, гранулярность коммитов внутри
вехи, имена символов для QMP.

### Требует остановки и вопроса

- Расширение языка (новая конструкция, изменение семантики) — по правилам
  handoff, только с отдельным коммитом, review и уведомлением владельца.
- Изменение scope/acceptance handoff, отказ от элемента «минимально готового
  порта» (пистолет, зомби, урон→смерть).
- Новая зависимость (библиотека, инструмент вне toolchain).
- Необходимость редактировать `docs/` (запрещено) или чужие незакоммиченные
  файлы.
- Force-push, push, удаление ветвей, переписывание истории.
- Утверждения о железе без M6.

### Формат блокера

```
BLOCKED: <что именно нельзя продолжить>
Причина: <факт/ошибка/противоречие в источниках>
Пробовал: <команды и результаты>
Нужно от пользователя: <решение/доступ/данные>
Можно продолжать: <что не зависит от блокера>
```

### Остановки

- Сейчас: после M0.
- Внутри вехи: при блокере по списку выше; при FAIL гейта, который нельзя
  исправить в рамках вехи; при отсутствии WAD для M2 (сборка без данных
  невозможна); при расхождении handoff с фактами платформы.
- Переход к следующей вехе — только после PASS gate-reviewer и записи PASS
  в этом файле.

### Границы

- Каждая веха M1–M5 принимается только по PASS от gate-reviewer; FAIL не
  «проглатывается» и не заменяется самоотчётом.
- M6 (железо) не блокирует M1–M5 и не может быть причиной PASS/FAIL для них.
- `docs/` — человеческий источник, не редактируется; замечания — сюда.
- Push не делается. Проверка отсутствия push:
  `git branch -r --contains HEAD` пуст.

## 10. Журнал

- 2026-11-24: M0 начат. Прочитаны handoff, references, findings, AGENTS,
  hardware, standalone-f427, extension-layer, language spec (ключевые
  разделы), compiler README, runtime README, линкер-скрипты.
- 2026-11-24: toolchain — OpenJDK 25.0.5.1, Maven 3.9.16 (wrapper),
  LLVM 23.1.5 (`/usr/bin`), QEMU 11.1.3, Python 3.14.10,
  kotlin-lsp 271.2085.0-EAP. `sh ./mvnw -ntp clean verify` с
  `LUCH_LLVM_BIN`/`LUCH_QEMU`: 271 test, 0 failures/errors/skips, BUILD SUCCESS.
- 2026-11-24: QEMU smoke на `examples/main.luch`: `state=2`, exit 0.
- 2026-11-24: команды 3.3–3.5 прогнаны дословно на `examples/main.luch`:
  qemu `image=744 B`, SRAM high-water 756 B, стек 130 316 B;
  flash `image=780 B`, SRAM 12 B, стек 196 596 B; CCM 0 B; assert'ы проходят.
- 2026-11-24: gate-reviewer, попытка 1 (M0Gate) — BLOCKED: провайдер
  `opencode-go/muse-spark-1.3-contributor:max` ответил
  `403 This model is not available in your country (type=RegionError)`.
  Конфиг агента статически соответствует требованию.
- 2026-11-24: gate-reviewer, попытка 2 (M0GateRetry-2, 1m52s) — **PASS**.
  Ревьюер независимо прогнал `clean verify` (271/0/0/0), QEMU smoke
  (`state=2`), сниппеты 3.4/3.5, cross-check tetris 8372 B, проверил
  `docs/`, отсутствие push и игрового кода. `FAILURES: none`.
  Гейт M0 принят; M1 не начата по указанию владельца.
- 2026-11-24: M1 — `examples/doom/main.luch`: кадр 1024 B в `.bss`, счётчики
  `doom_tick`/`doom_demo_status`. Сборка qemu: `.isr_vector` 392, `.text` 316,
  `.data` 0, `.bss` 1040, образ 708 B, SRAM high-water 1760 B, стек 129 312 B;
  `qemu_probe --state 2` → `QEMU state=2`. Запись прогона —
  `compiler/test-runs/2026-11-24-doom-m1.md`.
- 2026-11-24: проба таблиц — `static S[6000]` (36 000 B) собирается за 1.4 s,
  `.data` ровно 36 000 B; `const`-массивы компилятор материализует на стеке,
  поэтому геометрия — только `static`.
- 2026-11-24: M2 — `wad_subset.py` (stdlib): WAD → `generated/e1m1.luch`
  (+`e1m1.manifest.json`), 8 lump'ов, фильтр THINGS 1/3004. Рендер в
  `main.luch`: линейный обход 475 linedefs, z-buffer, near-clip 16,
  фокус 64, eye 41 (пол стартового сектора 0), дизеринг 25%/12.5%,
  210 тиков, кадр 1024 B. QEMU: `.text` 3100, `.data` 12736, `.bss` 1552,
  образ 16 240 B, SRAM 17 792 B, стек 113 280 B, CCM 0. Кадр:
  `e1m1-static.pbm` sha256 `45dd4724…a31602`, lit 3040, 40 wall-колонок;
  PNG рядом. Flash-профиль (досрочно): 16 272 B, SRAM 14 288 B. Запись —
  `compiler/test-runs/2026-11-24-doom-m2.md`.
- 2026-11-24: уточнение §2.5: PBM следует стандарту (1 = чёрный), поэтому
  lit-пиксели кадра пишутся в PBM как 0; PNG белый = lit. Формат кадра
  (`1 = lit` в битах FRAME) не менялся.
- 2026-11-24: компилятор — `if` с константным `bool` выбирает одну ветку при
  генерации IR, недостижимая ветка не эмитится (тест
  `constant conditions select one branch at compile time`). Это позволяет
  `DEMO_INPUT` убрать I2C/GPIO/DWT из QEMU-образа; полный набор — 272 теста.
- 2026-11-24: `wad_subset.py` — NODES читается как полные 28 B (bbox,
  children, partition line); манифест разделяет `wad_record_bytes` и
  `emitted_bytes`. `e1m1.luch` перегенерирован (sha256 `6d9e0b91…1e523`);
  M2-гейт проверял предыдущую версию `4a50ae63…090970`.
- 2026-11-24: M2-гейт — `M2GateRetry` PASS (независимая пересборка,
  `demo_check`, sha256, §3.4, suite 271/0/0/0). Первый `M2Gate` вернул
  оборванный вызов инструмента без вердикта; это сбой, не FAIL.
- 2026-11-24: const-if — `if` с константным `bool` сворачивается в
  `LlvmEmitter.emitIf`; это оптимизация генерации, не новый конструкт и не
  изменение семантики, поэтому EXT-PORT не заводился. Поведение закреплено
  тестом, README дополнен.
- 2026-11-24: M3-гейт — `M3Gate` PASS (2m42s): пересборка 18 292 B,
  `QEMU state=2`, `--expect` px/py/blocked, совпадение кадра и sha256,
  §3.4, MMIO-аудит, suite 272/0/0/0. Замечание о порядке записи M2 —
  книжный пропуск, исправлен предыдущим пунктом.
- 2026-11-24: M4-гейт — `M4Gate` PASS (3m35s): пересборка, 8 `--expect`,
  sha256 кадра, §3.4/3.5, независимая LOS-симуляция (false на 20/40,
  true с 54, 7×15 → HP 0 на 180), suite 272/0/0/0. Замечание о дублях
  чекбоксов M2/M4 исправлено.
- 2026-11-24: M5-гейт — `M5Gate` PASS (2m42s): flash ELF/BIN/map,
  настоящий ld.lld map, §3.5 (21 204/14 560/182 048/CCM 0), QEMU M4
  повторён без изменений кадра, suite 272/0/0/0. Замечание §11
  про список изменений компилятора исправлено.
- 2026-11-24: M5 — компилятор пишет `-Map` рядом с ELF/BIN (опциональный
  путь `FirmwareBuilder.build(..., map)`; CLI выводит `<output>.map`).
  Flash-сборка: 21 204 B flash, SRAM 14 560 B, стек 182 048 B, CCM 0;
  map 18 382 B. QEMU-прогон M4 после изменения: тот же кадр
  `7fdf470a…1d38`, все 8 `--expect` проходят. На железе не запускалось.
- 2026-11-24: M4 — пистолет/hit-scan (`visible()` — строгое пересечение
  отрезков с solid linedef; конус |lat| ≤ 16), два зомби (цель A HP 20,
  стрелок B с каденцией 20 тиков и уроном 15), HP игрока 100, ammo 50,
  спрайты 56 units через z-buffer, пистолет в кадре. Сценарий: A убит на
  тике 70, B теряет LOS на 20/40 (ветка false), затем 7 попаданий,
  игрок мёртв на 180, `doom_blocked = 1`, статус 2 на 210. QEMU:
  `.text` 7792, `.data` 12980, `.bss` 1568, образ 21 172 B, SRAM 22 752 B,
  стек 108 320 B, CCM 0; кадр `e1m1-combat.pbm` sha256 `7fdf470a…1d38`,
  lit 4210. Flash: 21 204 B, SRAM 14 560 B. Запись —
  `compiler/test-runs/2026-11-24-doom-m4.md`.
- 2026-11-24: M3 — `demo_input.luch` (SCRIPT 210 B, `DEMO_INPUT = true`,
  аппаратная ветка `keypad.scan()`), `bus.luch`/`keypad.luch` скопированы из
  tetris; движение 4 units/tick, коллизия — окружность 16 против solid
  linedef с целочисленным `isqrt`. QEMU: `.text` 4944, `.data` 12948,
  `.bss` 1564, образ 18 292 B, SRAM 19 868 B, стек 111 204 B, CCM 0.
  Позиция (1056, −2896), первый блок на тике 180, `doom_blocked = 1`;
  кадр `e1m1-moved.pbm` sha256 `50ff9a2f…09fc2`, lit 4800. Flash-профиль
  (досрочно): 18 324 B, SRAM 14 524 B. Запись —
  `compiler/test-runs/2026-11-24-doom-m3.md`.

## 11. Итоговый отчёт M5

### Что работает

- E1M1 загружается только из сгенерированных таблиц (`generated/e1m1.luch`),
  полный WAD в репозиторий и в образ не попадает.
- Кадр 128x64 1-bit: линейный обход 475 linedefs, z-buffer, near-clip,
  дизеринг пола/потолка; PBM/PNG + sha256 снимаются из QEMU.
- Ввод: scripted-таблица на 210 тиков (forward + fire) и компилируемая
  аппаратная ветка клавиатуры под `DEMO_INPUT = false`.
- Движение 4 units/tick с коллизией окружности 16 против solid linedefs.
- Пистолет (hit-scan, LOS, ammo), два зомби (HP 20 и стрелок), урон,
  смерть игрока; сценарий заканчивается `doom_demo_status = 2`.
- F427 build-профиль собирает ELF/BIN/map в пределах лимитов.

### Команды и проверки

```bash
cd compiler
sh ./mvnw -ntp clean verify                       # 272/0/0/0
java -Xmx2g -jar target/compiler-0.1.0-SNAPSHOT.jar examples/doom/main.luch \
  --profile qemu --llvm-bin /usr/bin -o target/doom/doom-qemu.bin
python3 examples/doom/tools/demo_check.py --qemu /usr/bin/qemu-system-arm \
  --bin target/doom/doom-qemu.bin --elf target/doom/doom-qemu.elf \
  --pbm /tmp/e1m1.pbm --png /tmp/e1m1.png --expect-state 2 --expect-tick 210 \
  --expect doom_player_hp=0 --expect doom_zombie_hp=0 \
  --expect doom_zombie_dead=1 --expect doom_demo_status=2 \
  --expect doom_blocked=1 --expect doom_ammo=48 \
  --expect doom_px=1056 --expect doom_py=-2896
java -Xmx2g -jar target/compiler-0.1.0-SNAPSHOT.jar examples/doom/main.luch \
  --profile flash --llvm-bin /usr/bin -o target/doom/doom-flash.bin
# §3.5 size snippets: flash 21 204 B, SRAM 14 560 B, стек 182 048 B, CCM 0
```

Все гейты M0–M5 приняты `gate-reviewer` (PASS); вердикты и остаточные риски —
в §8.

### Бюджет

| Область | Занято | Лимит | Запас |
|---|---|---|---|
| Flash, load image | 21 204 B | 2 097 152 B | 2 075 948 B |
| SRAM (`.data`+`.bss`+стек 2 KiB) | 16 608 B | 196 608 B | 180 000 B |
| CCM | 0 B | 65 536 B | 65 536 B |
| QEMU-образ | 21 172 B | 131 072 B | 109 900 B |

### Расширения

Новых EXT-PORT-файлов нет. Изменений компилятора два: свёртка `if` с
константным `bool` в `LlvmEmitter` (оптимизация генерации, не новый конструкт
и не изменение семантики; тест `constant conditions select one branch at
compile time`) и запись `ld.lld -Map` рядом с ELF/BIN (диагностический
артефакт, профиль и образ не меняет).

### Отклонения от HANDOFF

- BSP/SEGS/SSECTORS/NODES не используются рендером (линейный обход);
  `NODES` генерируются полностью (28 B) для будущего BSP, но код их не читает.
- Урон фиксирован (10 пистолет, 15 зомби) вместо броска 5..15 / 3..15;
  каденция стрелка 20 тиков; два зомби вместо AI-состояний.
- Нет HUD, меню, automap, звука, сейвов, PWAD — non-goals HANDOFF.
- Движение без 16.16 thrust/sliding; fixed-point сведён к Q14-умножению.

### Не проверено на железе

F427-сборка не запускалась: OLED по I2C, клавиатура через PCA9538, PLL
168 МГц, DWT-задержки, реальные тайминги кадра — статус **NOT VERIFIED**,
это M6. QEMU `netduinoplus2` — F405, поэтому его прогоны ничего не
доказывают про периферию F427.

## 12. Расширение: E1–E4 (ветка `feature/doom-port-expansion`)

Ветка создана от `39b3e25` (M5 принят). Платформа, формат кадра и бюджет не
меняются; M6 по-прежнему не начат. Каждый гейт E1–E4 принимается только по
`VERDICT: PASS` нового read-only gate-reviewer. Бюджет — два полных цикла
review на гейт; после второго FAIL допустимо только doc-only подтверждение
исправления тем же reviewer'ом.

### E1 — единый controller tick

Один тик фиксированного шага 1/35 s (как Doom tic): битовая маска кнопок →
края → движение/поворот → действие. `demo_input.SCRIPT` и `keypad.scan()`
возвращают одну и ту же маску, поэтому scripted и аппаратная ветки проходят
через один и тот же `controller_tick`; различается только источник маски
(`DEMO_INPUT`).

Биты: 0 forward, 1 back, 2 turn left, 3 turn right, 4 strafe left, 5 strafe right,
6 fire, 7 use, 8 run, 9/10/11 weapons 1/2/3.

- Движение: 4 map units/тик шагом, 8 бегом; назад — те же 4/8; стрейф 4.
- Поворот: 640 BAM/тик (3.52°), как `TURN` в Doom.
- `front` (pressed) — use и выбор оружия; `held` — движение, поворот, огонь;
  `released` не вычисляется: хранится только `pressed` (фронт), действиям
  отпускание пока не нужно. Непрерывное удержание даёт повтор движения;
  дискретные действия срабатывают один раз за нажатие.
- Одновременные кнопки — одна маска, порядок обработки фиксирован: use/выбор
  оружия, поворот, движение, огонь (`doom_btn_prev` обновляется в конце).
- Коллизия: `try_move` проверяет круг радиусом 16 по всем solid-линиям; при
  блокировке позиция не меняется, `doom_blocked=1`, поворот и остальные
  действия продолжают работать.

Скрипт E1 (240 тиков): 4 тика стрейф влево и 4 вправо в закрытой стартовой
комнате, 60 вперёд, 16 влево, 16 вправо, 20 назад, 71 бег вперёд (последний
шаг упирается в стену коридора), use удерживается 4 тика, на тике 8 запрос
оружия 2 при наличии только пистолета, 15 тиков поворота влево в блоке, один
выстрел.

Проверка: `compiler/test-runs/2026-11-24-doom-e1.md`;
`compiler/examples/doom/artifacts/e1m1-controls.pbm|.png|.pbm.sha256`
(sha256 `6d8b7f9f…c9afea4`). QEMU: `state=2 tick=240 lit=6017`.
Assertions: `doom_px=1056`, `doom_py=−2896`, `doom_ang=6784`,
`doom_blocked=1`, `doom_use_requests=1`, `doom_ammo=49`, `doom_weapon=0`
(оружие 2 не выбрано, потому что не принадлежит игроку), `doom_player_hp=10`
(зомби B продолжает стрелять — боевой путь не сломан).

Бюджет E1: QEMU image 22 640 B, SRAM high-water 24 224 B, stack 106 848 B,
CCM 0; F427 image 22 672 B, SRAM 15 312 B, stack 181 296 B, CCM 0.

Отклонения E1: `released` не влияет на действия (нет оружия с зарядкой);
повтор use/переключения оружия не реализован — в Doom это дискретные действия;
аппаратная маска клавиатуры проверяется только сборкой (M6). Поворот и стрейф
согласованы между собой, но рендер M2 остаётся зеркальным относительно vanilla
Doom (восток на экране слева); выравнивание с vanilla — отдельная задача после
E3, оно затронет принятые артефакты M2.

Gate E1: **PASS** (`E1GateFinal`, HEAD `888377d02a`). Цикл 1 (`E1Gate`) — FAIL:
стрейф L/R перепутаны местами, stack 106 336 вместо 106 848, ложное утверждение
о `released`. Цикл 2 (`E1GateRetry`) — FAIL: скрипт потерял запрос оружия 2,
документы это утверждали. После фикса 224751b повторная проверка (`E1GateFinal`)
нашла только номер тика 12 вместо 8; doc-only фикс 888377d0, подтверждение PASS.
Evidence: `state=2 tick=240`, все 10 `--expect`, sha256 `6d8b7f9f…c9afea4`,
PBM байт-в-байт, suite 272/0/0/0, QEMU 22 640/24 224/106 848, F427
22 672/15 312/181 296, CCM 0, `docs/` не тронут, push нет.

### E2 — HUD, pickups, пистолет/дробовик/пулемёт

HUD — нижние 8 строк кадра, перерисовываются последними после оружия: 3x5
глифы, `HP nnn` (x=2/6/11), `B nnn` для пуль или `S nnn` для патронов
дробовика (x=44/48), `W n` (x=100/104). Строка очищается и рисуется заново
каждый тик, поэтому кадр всегда содержит полный HUD. `demo_check` проверяет
20..400 lit-пикселей в полосе и непустые полосы HP и патронов.

Pickups (коллизия — радиус 16): аптечка +25 (cap 100), обойма +20 (cap 200),
дробовик — бит 2 в `doom_owned` и +8 патронов (cap 50), пулемёт — бит 4 и
+40 пуль (cap 200). Координаты на линии старта: y = −3550 (обойма), −3480
(дробовик), −3410 (пулемёт), −3340 (аптечка).

Оружие: пистолет — 1 пуля, урон 10, cadence 12; дробовик — 1 патрон, три
дробины по 5, разброс ±256 BAM, cadence 24; пулемёт — 1 пуля, урон 8,
cadence 4, чередование ±64 BAM. У каждого свой боезапас; переключение — 7
тиков, во время переключения огонь запрещён; `doom_muzzle=3` даёт вспышку на
3 кадра. Автоприцел — `|lat| <= 16` при видимости по solid-линиям.

Скрипт E2 (240 тиков): 71 вперёд (четыре pickup'а), выстрелы 72/84 (зомби A),
запрос оружия 2 на 90, семь правых поворотов 91–97, выстрелы дробовика 100 и
124 (зомби B), запрос оружия 3 на 130, огонь 133–168 (из-за cadence
дробовика пулемёт начинает с 148: шесть выстрелов), семь левых поворотов
172–178, use 180–182, бег 185–239 (последний шаг упирается в стену).

Проверка: `compiler/test-runs/2026-11-24-doom-e2.md`;
`compiler/examples/doom/artifacts/e1m1-arsenal.pbm|.png|.pbm.sha256`
(sha256 `c5d7405b…da4620`), `state=2 tick=240 lit=4969 hud=114`.
Assertions: `doom_player_hp=70`, `doom_ammo=102`, `doom_shells=6`,
`doom_weapon=2`, `doom_owned=7`, `doom_pickups_taken=4`, оба зомби мертвы,
`doom_shots=10`, `doom_flash_seen=1`, `doom_blocked=1`, `doom_px=1056`,
`doom_py=−2900`, `doom_ang=16384`.

Бюджет E2: QEMU image 26 256 B, SRAM high-water 27 888 B, stack 103 184 B,
CCM 0; F427 image 26 304 B, SRAM 15 408 B, stack 181 200 B, CCM 0.

Отклонения E2: разброс дробовика и пулемёта фиксированный, не random;
урон и cadence — константы; аптечка всегда +25, без respawn; переключение
без анимации подъёма/опускания; зомби B наносит 10 (минимум Doom `posattack`),
чтобы игрок дожил до конца демо; HUD живёт в `main.luch`, потому что `ref`-
параметр не может заимствовать модульный `static` (`BORROW_STATIC`).

Gate E2: **PASS** (`E2GateRetry`, HEAD `b84de4d8a5`). Цикл 1 (`E2Gate`) вернул
оборванный tool-call без вердикта — инфраструктурный сбой, не FAIL; цикл 2 дал
PASS. Evidence: suite 272/0/0/0 (25.1 s), `state=2 tick=240`, все 17
`--expect` (включая `doom_demo_status=2`, `doom_use_requests=1`,
`doom_pending=2`, `doom_next_player_shot=172`, `doom_muzzle=0`), PBM/PNG
байт-в-байт, HUD-полоса `hud=114` (строки 57–61 заняты, 56/62–63 чисты),
QEMU 26 256/27 888/103 184, F427 26 304/15 408/181 200, CCM 0, MMIO/SCS/DWT
ноль, keypad/bus отсутствуют, WAD-строк нет, `docs/` не тронут, push нет.
Residual risks: старые E1/M4 демо не перезапускались (их артефакты на месте);
F427-периферия и тайминги — M6; фиксированный разброс и отсутствие анимации
переключения — задокументированные отклонения.

### E3 — дверь, chase-враг, exit

Дверь — односторонняя линия 44 (x 968..1216, y=−2880), тот самый сегмент,
в который упирался E2-бег. `use` в радиусе 64 по y и в диапазоне x открывает
её: `solid()` и рендер перестают учитывать линию, `doom_door_open=1`.
Анимации, текстур и створок нет — это удаление стены.

Imp за дверью (1056,−2650), 40 HP, состояние 0 idle / 1 telegraph / 2 cooldown:
пока дверь закрыта, неактивен; после открытия преследует игрока со скоростью
2 map units/тик (коллизия круга 16 по стенам), в радиусе 180 включает
telegraph на 2 тика (два lit-глаза), затем наносит 12 и уходит в cooldown 30
тиков. Все три оружия могут ранить imp через `fire_at(..., which=2)`.

Exit — пересечение `doom_py > −2760` при открытой двери; `doom_demo_status=2`
теперь требует `doom_exit=1` и хотя бы одного попадания по imp.

Скрипт E3 (300 тиков): E2-открытие 0–178 без изменений; с 185 forward+run;
на 234–236 импульс use (385) в радиусе двери; дверь открывается, игрок
проходит линию 44, на 257 пересекает exit; на 248 (до пересечения exit)
один выстрел пулемёта по imp (40→32 HP). Два telegraph'а и два удара imp:
HP 70→58→46. Imp не бьёт через стены: и вход в telegraph, и попадание
проверяют `visible()` и дальность.

Проверка: `compiler/test-runs/2026-11-24-doom-e3.md`;
`compiler/examples/doom/artifacts/e1m1-imp-exit.pbm|.png|.pbm.sha256`
(sha256 `14f29027…735b8d`), `state=2 tick=300 lit=4942 hud=113`.
Assertions: `doom_door_open=1`, `doom_exit=1`, `doom_imp_hits=2`,
`doom_imp_telegraph_seen=2`, `doom_imp_hp=32`, `doom_imp_dead=0`,
`doom_player_hp=46`, `doom_ammo=101`, `doom_shots=11`, `doom_px=1056`,
`doom_py=−2412`, `doom_ang=16384`, прежние pickup/оружие/зомби-инварианты.

Бюджет E3: QEMU image 28 832 B, SRAM high-water 30 492 B, stack 100 580 B,
CCM 0; F427 image 28 864 B, SRAM 15 692 B, stack 180 916 B, CCM 0.

Отклонения E3: дверь — удаляемая стена без анимации; imp — hitscan с
telegraph'ом, не бросает снаряды; imp проверяет `visible()` и дальность и при
входе в telegraph, и при попадании, поэтому не бьёт через стены; imp не
блокирует игрока и не убит в демо (один выстрел доказывает путь урона);
аппаратная клавиатура не задействована (M6).

Gate E3, цикл 1 (`E3GateRetry`, deepseek): **FAIL**. Два дефекта:
`draw_imp` читал `doom_zbuf[sx]` при `sx` вне 0..127 (воспроизведено
turn-in-place скриптом: QEMU `state=4 error=10`); в документах выстрел по imp
указан на тике 260, а единственный `321` стоит в `SCRIPT[248]`
(`doom_next_player_shot=252`). Исправления: guard `sx < 0 || sx >= SCREEN_W`
перед z-buffer; imp проверяет `visible()` и дальность при входе в telegraph и
при попадании; оба документа исправлены на тик 248. Артефакт не изменился
(sha256 `14f29027…735b8d`), QEMU 28 832/30 492/100 580, F427
28 864/15 692/180 916, CCM 0. Turn-in-place вариант после фикса даёт
`QEMU state=2`, а не fault. Повторная проверка — цикл 2.

Gate E3, цикл 2 (`E3GateFinal`, deepseek, HEAD `6c83fc555a`): **PASS**,
`FAILURES: none`. Evidence: suite 272/0/0/0; `state=2 tick=300`, все 17
`--expect` и `doom_next_player_shot=252`/`doom_use_requests=1`; PBM/PNG/
`.sha256` байт-в-байт (`14f29027…735b8d`); guard `sx < 0 || sx >= SCREEN_W`
перед z-buffer; turn-in-place вариант на HEAD даёт `state=2`, а точный pre-fix
исходник `9b6cbd8` с тем же скриптом — `state=4 error=10`; imp проверяет
`visible()`/дальность при telegraph и попадании; `321` только в
`SCRIPT[248]`, документы совпадают; QEMU 28 832/30 492/100 580, F427
28 864/15 692/180 916, CCM 0; MMIO/keypad/bus/WAD-строк нет; все прошлые
артефакты совпадают с хешами; `docs/` пуст, push нет, M6 не начат.
Residual risks: E1/E2 отдельные скрипты больше не лежат в дереве
(`demo_input.luch` — E3-версия), их QEMU-прогон из HEAD не воспроизводится,
но артефакты/хеши действительны, а E3 повторно проверяет механики; M6 и
F427-периферия не проверены; упрощения двери/imp задокументированы.

### E4 — stretch: armor, damage flash, keycard, charger, intermission

Реализовано поверх принятого E3 без изменения платформы и формата кадра:

- **Armor:** pickup kind 4 (+50, cap 100), `take_damage(d)` поглощает `d/3`
  (не больше остатка armor), остаток идёт в HP; через него проходят shot
  зомби (10), удар imp (12) и удар charger (20). HUD показывает `A` и две
  цифры armor; строка HP/A/B/W укладывается в x 2..115.
- **Damage flash:** 3 тика lit-рамки по периметру кадра после любого урона;
  `doom_damage_events` считает попадания, `doom_damage_flash` гаснет в main.
- **Keycard:** pickup kind 5 ставит `doom_key=1`; `use` открывает дверь
  только при наличии карты. Вариант без карты (`/tmp`) заканчивает демо
  `state=2`, но `door_open=0`, `exit=0`, `intermission=0`, `status=1`.
- **Charger:** chase-враг 8 HP, скорость 3 units/тик, range 200 (40000),
  telegraph 1 тик, урон 20, cooldown 30; убивается одним патроном пулемёта,
  `doom_charger_dead=1` входит в условие `doom_demo_status=2`.
- **Intermission:** после exit рендер заменяется экраном `EXIT`, `KILL`,
  `ITEM`, `TIME` (числа из `doom_kills`, `doom_pickups_taken`, `doom_tick+1`).

Скрипт остаётся 300 тиков; новые pickup'ы (key на −3580, armor на −3440)
стоят на пути и подбираются на 9-м и 44-м тиках. Итог: HP 49, armor 24,
damage events 7, kills 3, pickups 6, ammo 101, shells 6, weapon 2, imp HP 32,
charger dead, exit/intermission 1, frame sha256
`e11e5d13…79fdd7`, `compiler/examples/doom/artifacts/e1m1-full.*`.
HUD-кадр с armor снят отдельно при `TICKS=220`: `hud=148`, `armor=38`.

Бюджет E4: QEMU image 31 824 B, SRAM high-water 33 540 B, stack 97 532 B,
CCM 0; F427 image 31 856 B, SRAM 15 812 B, stack 180 796 B, CCM 0.

Отклонения E4: armor — один тир без шлемов; flash — рамка, не палитра;
keycard только синяя, без сообщений и иконки; charger — melee-вариант
поведения imp, не монстр Doom; intermission — статичная сводка без перехода
на следующий уровень.

Проверка: `compiler/test-runs/2026-11-24-doom-e4.md`.

Gate E4 (`E4Gate`, deepseek, HEAD `9c090ccbec`): **PASS**, `FAILURES: none`.
Evidence: suite 272/0/0/0; `state=2 tick=300`, все 19 `--expect`; кадр
`sha256=e11e5d13…79fdd7`, PBM/PNG/`.sha256` байт-в-байт; keyless-вариант —
`status=1`, `door_open=0`, `exit=0`, `intermission=0`; HUD-вариант `TICKS=220`
— `hud=148`, `armor=38`, расшифровка `HP079 A38 B102 W3`; арифметика armor
(26 поглощено, 24 осталось, 49 HP) сходится; QEMU 31 824/33 540/97 532,
F427 31 856/15 812/180 796, CCM 0; MMIO/keypad/WAD/TODO нет; `docs/` пуст,
push нет, все прошлые артефакты совпадают с хешами.
Residual risks: armor HUD показывает только две цифры (100 недостижим на
уровне); damage flash подтверждён кодом, но не отдельным кадром; E1–E3
артефакты больше не воспроизводятся из HEAD (общий сценарий стал E4), их
хеши целы; M6/F427-периферия не проверены.

Повторная проверка `E4GateMuse` (gate-reviewer, muse-spark, HEAD `6bad133008`):
**PASS**, `FAILURES: none`; тот же кадр и 19 expects, keyless/HUD-варианты,
F427 31 856/15 812/180 796, CCM 0; diff `9c090ccbec..HEAD` — только этот
документ.

## 13. Итог расширения E1–E4

Что добавлено к принятому M0–M5:

- контроллер с фиксированным шагом: вперёд/назад, поворот 640 BAM/тик,
  стрейф, бег, fire, use, переключение оружия; edge-события (pressed) для
  use/слотов, удержание для огня; коллизии не ломают управление;
- HUD: HP, armor, боезапас, слот оружия; 1-битный шрифт, без мерцания;
- подбираемое: аптечка, патроны, дробовик, пулемёт, armor, keycard;
- оружие: пистолет (10), дробовик (3×5), пулемёт (8), отдельный боезапас,
  кулдауны, вспышка;
- враги: zombieman, imp (chase + telegraph + cooldown), melee charger;
- мир: открываемая дверь по keycard, exit-триггер, intermission со
  статистикой;
- stretch: armor (поглощает треть), damage flash на 3 кадра.

Проверки (все — на HEAD `6bad133008`):
`sh ./mvnw -ntp clean verify` — 272/0/0/0; QEMU demo `state=2 tick=300`,
19 `--expect`, кадр `sha256=e11e5d13…79fdd7`; keyless-вариант `status=1`;
HUD-вариант `TICKS=220` — `HP079 A38 B102 W3`.

Бюджет: QEMU image 31 824 / 131 072 B, SRAM high-water 33 540 B, stack
97 532 B, CCM 0. F427: image 31 856 / 2 097 152 B, SRAM 15 812 / 196 608 B,
stack 180 796 B, CCM 0 / 65 536 B.

Отклонения: линейный обход стен вместо BSP; armor HUD — две цифры (100
недостижим); damage flash проверен кодом, не кадром; E1–E3 сценарии заменены
общим E4-сценарием (их кадры и хеши сохранены); второй уровень не делался —
потребовал бы переключения всех статических таблиц геометрии и переработки
render/collision; звук, меню, сохранения, автомап, PWAD не входят в цель.

Не проверено на железе: F427-периферия (дисплей, клавиатура, таймеры),
реальные тайминги, M6. Статус железа — NOT VERIFIED.

## 14. Фиксированный темп: SysTick + accumulator (ветка `feature/doom-port-timing`)

Проблема: игровое время было привязано к кадрам — на железе скорость игры
равнялась бы FPS. Решение — вариант 3 из плана: аппаратный SysTick 1 кГц,
счётчик миллисекунд в `atomic_u32`, аккумулятор с ограничением догоняющих
тиков.

Архитектура (`compiler/examples/doom/timing.luch`):

- `CPU_HZ = 16000000` — runtime не включает PLL, после reset ядро на HSI;
  при переходе на 168 МГц пересчитать `LOAD` (`CPU_HZ/1000-1 = 15999`);
- `TICK_MS = 28` → 35.7 Гц, +2% к Doom 35 Гц; чередование 28/29 мс
  отклонено как усложнение без выгоды;
- `MAX_CATCH_UP = 4`: за кадр догоняется максимум 4 тика, больший backlog
  сбрасывается к `now` (spiral of death исключён; при устойчивом FPS < 9
  игра честно замедляется);
- `#[isr(stdlib.Irq::SysTick)]` инкрементирует `static MS: atomic_u32`
  через `@atomic_fetch_add`, main читает `@atomic_load` — компилятор
  не менялся, всё уже было в языке;
- аккумулятор (`behind/catch_up/next_last`) — чистые функции над `u32`,
  вычитание wrap-safe (rollover через 49.7 суток не ломается);
- QEMU-путь не изменился: `DEMO_INPUT = true` даёт ровно один тик на кадр,
  кадр `e11e5d13…79fdd7` байт-в-байт совпадает с принятым E4-артефактом.

Проверки (`compiler/test-runs/2026-11-24-doom-timing.md`):

- suite 272/0/0/0;
- `tools/timing_check.py` — детерминированные кейсы аккумулятора в QEMU
  (без SysTick): 0/27/28/29 мс, ровно 4 due без сброса, 5+ due → cap 4 +
  сброс к `now`, u32-wrap;
- hardware-вариант (`DEMO_INPUT = false`, /tmp-сборка): в flash main вызывает
  `timing.init_hardware`, есть записи 0xE000E014/018/010 и реальный
  `__luch_irq_15`; канонический QEMU-образ — ни одной записи в SysTick,
  таймер не включается;
- в QEMU-образе вектор SysTick занят обработчиком, который никогда не
  вызывается — осознанное следствие того, что `#[isr]` линкуется всегда.

Бюджет после изменения: QEMU image 31 968 (было 31 824), SRAM high-water
33 688, stack 97 384; F427 image 32 016 (было 31 856), SRAM 15 812 →
15 816, stack 180 792; hardware-вариант F427 image 32 288, SRAM 14 620,
stack 181 988; CCM 0. Все лимиты соблюдены.

Отклонение от плана: этапы T1 и T2 закрыты одним коммитом и двумя
параллельными gate-ревью (аккумулятор; hardware-аудит) — `timing.luch`
несёт обе части, разделять их churn'ом не стали.

Не проверено: реальный темп 1 кГц на плате, дрейф HSI, поведение при
включённом PLL. Это территория M6. Статус железа — NOT VERIFIED.

Gate T1 (`T1Gate`, muse-spark, HEAD `97b9bab257`): **PASS**, `FAILURES: none`.
Suite 272/0/0/0; канонический кадр `e11e5d13…79fdd7`, PBM/PNG байт-в-байт;
`timing_check` → `QEMU state=2`; арифметика аккумулятора пересчитана вручную
(включая wrap 4294967280+28 → 12); в QEMU-образе нет ни одного вызова
timing-функций и записей в SysTick; порядок decay muzzle/flash сохранён,
эквивалентность TIME подтверждена совпадением хеша кадра; прошлые артефакты
совпадают; `docs/` пуст, push нет.

Gate T2 (`T2Gate`, muse-spark, тот же HEAD): **PASS**, `FAILURES: none`.
Hardware-вариант пересобран: `bl timing.init_hardware`, LOAD=15999,
VAL=0, CTRL=7 (`movw/movt` 0xE000E014/018/010), слот 15 = реальный
`__luch_irq_15` @0x80049cc; канонический QEMU — ноль SysTick-записей,
слот 15 занят, но таймер не включён; размеры 31 968/33 688/97 384,
32 016/15 816/180 792, hw 32 288/14 620/181 988, CCM 0; диф `c024fc6540..HEAD`
не трогает `compiler/src`; `docs/` пуст, push нет.

Gate T3 (`T3Gate`, muse-spark, HEAD `99908c43c7`): **PASS**, `FAILURES: none`.
§14 и run record сверены с кодом и числами; диф `c024fc6540..99908c43c7` —
8 файлов, `compiler/src` не тронут; `docs/` пуст; WAD-байт в диффе нет;
маркеров TODO/stub нет; `timing_check` → `QEMU state=2`; PR #15 не содержит
timing-коммитов (`feature/doom-port..HEAD` = 3 коммита), push нет.

### Визуализация (2026-11-24)

`compiler/examples/doom/tools/demo_video.py` — самодостаточный механизм
(одна команда `python3 examples/doom/tools/demo_video.py --qemu
/usr/bin/qemu-system-arm`): копирует `examples/doom` во временную папку,
внедряет capture-патч (якоря `static doom_frame`, `let last`, `render(...)`
должны встречаться ровно один раз — иначе скрипт падает, а не портит
результат), добавляет `static CAPTURE: u8[76800]` и копирование каждого 4-го
кадра (тики 4..300), собирает QEMU-образ, доводит демо до `state=2`,
выгружает буфер одной командой QMP `memsave` (путь в кавычках — парсер HMP
иначе читает его как выражение), проверяет, что кадр тика 300 байт-в-байт
равен `artifacts/e1m1-full.pbm` (sha256 `e11e5d13…79fdd7`), и пишет GIF в
`compiler/target/doom/anim/doom.gif` (512x256, кадр 28 мс, lit = белый).
Воспроизводимость проверена перезапуском с нуля: тот же GIF 60 141 B.
Артефакты лежат в `target/` и не коммитятся. Побочный эффект: .bss
capture-сборки 78 520 B (SRAM ~110 KiB < 128 KiB) — только для захвата,
канонические образы не меняются.
