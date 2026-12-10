# Doom на Luch

Порт Doom для SDK-1.1M: два уровня E1M1/E1M2, 128×64 1-bit кадр, QEMU
`netduinoplus2` и flash-профиль STM32F427. Общий движок лежит в `src/`, а вход
и платформа выбираются `#[cfg]` по профилю; отдельных деревьев под QEMU и
flash нет.

Требования и статус: [knowledge-base/doom-status.md](../../knowledge-base/doom-status.md),
план и приёмка: [R-DOOM-1](../../specs/2026-11-25-doom-port.md).

## Сборка

Из этого каталога:

```bash
LUCH=${LUCH:-../../compiler/dist/linux/luch/bin/luch}
$LUCH src/main.luch --profile qemu --llvm-bin /usr/bin -o /tmp/doom-qemu.bin
$LUCH src/main.luch --profile flash --llvm-bin /usr/bin -o /tmp/doom-flash.bin
```

`--profile qemu` выбирает `entry_qemu` и `platform_qemu`, `--profile flash` —
`entry_flash` и `platform_flash`. Неактивная пара не загружается. Для `.bin`
нужны `clang`, `ld.lld` и `llvm-objcopy` LLVM 23.1; путь передаётся через
`--llvm-bin`.

### Прошивка платы

Firmware и ассеты собираются в один padded-образ: firmware занимает
`0x08000000..0x08040000`, ассеты начинаются с `0x08040000`. Это одна
flash-операция на холодный запуск, а не две последовательные.

```bash
mkdir -p build
$LUCH src/main.luch --profile flash --llvm-bin /usr/bin -o build/doom-flash.bin
python3 tools/build_flash_image.py --firmware build/doom-flash.bin \
    --assets assets/doom_assets.bin --out build/doom-combined.bin
(cd build && sha256sum -c doom-combined.bin.sha256)
```

Полный порядок запуска, recovery, CCM-диагностика и перепроверка T-13:
[BOARD_RUN.md](BOARD_RUN.md). Аппаратная приёмка ещё не выполнена.

Если `compiler/dist` не содержит свежий пакет, пересоберите его из корня
репозитория:

```bash
sh compiler/tools/build-app.sh
```

### Ассеты

`assets/doom_assets.bin` — сгенерированный контейнер, а не исходник. Он
не хранится в Git; перед QEMU-тестами его нужно собрать из `DOOM1.WAD` v1.9:

```bash
WAD=${WAD:-/tmp/wadpkg/usr/share/games/doom/doom1.wad}
python3 tools/build.py --wad "$WAD" --out assets/doom_assets.bin \
    --manifest assets/manifest.json --report assets/report.md
```

Без WAD тесты `test_wad`/`test_build` полностью или частично пропускаются;
QEMU-тесты используют уже собранный `assets/doom_assets.bin`. Бюджет
443 386 B; текущий размер — 436 014 B. Конвертер не пишет в `docs/`.

## Управление

В flash-профиле клавиатура 3×4: `2` — вперёд, `8` — назад, `4`/`6` —
поворот, `5` — огонь, `0` — открыть дверь/нажать переключатель. В QEMU
движение и действия задаются tape: `forward`, `strafe`, `action` (маски 1/2/4 —
биты 0/1/2: use/fire/pickup), `turn` на кадр. Клавиатура 3×4 сидит на
PCA9538 (`0x71`), дисплей SSD1306 (`0x3C`) — на I2C1, 400 кГц.

Опрос клавиатуры делает три прохода матрицы за кадр с задержкой
установления ~71 мкс, дополнительно опрашивает её в середине кадра и
удерживает направление/`use` ещё один кадр. Это снижает пропуски коротких
нажатий и дребезг мембранных контактов; `fire` не защёлкивается, чтобы не
было лишних выстрелов.

На плате можно отключить клавиатуру и задать детерминированный проход через
CCM tape: `0xA5` в `0x10000004`, карта 0/1 в `0x10000008`.
`tools/board_capture.py` записывает tape, сбрасывает плату и сохраняет кадр,
CCM-диагностику и FPS в JSON. Подробности — в `BOARD_RUN.md`.

HUD: `H` — HP, `A` — armor, `B` — bullets (текущий боезапас). Группы
разделены промежутками; цифры 3×5, подписи `H/A/B` — легенда.

В кадре также рисуется оружие от первого лица: пистолет, дробовик, пулемёт,
ракетница и бензопила. Есть покой, выстрел, подъём/опускание, покачивание
при ходьбе, вспышка и краткое повышение света. Кадры берутся из существующего
контейнера и масштабируются в 2/5 на ходу, поэтому `doom_assets.bin` не
меняется; плазма и BFG (id 5/6) в E1M1/E1M2 недоступны и не рисуются. Это
намеренное отклонение от vanilla psprite-масштаба, см.
[R-DOOM-3](../../specs/2026-12-10-doom-weapon.md).

Выстрел имеет cooldown, равный длительности fire-анимации оружия: одно
нажатие даёт один выстрел, удержание — автоогонь в темпе анимации.
Пистолет — 9 кадров, дробовик — 18, пулемёт — 2, ракетница — 9,
бензопила — 4.

## Диагностические программы

Каждый пробник — отдельный `run` в `src/probes/`, выбор идёт через feature:

```bash
$LUCH src/main.luch --profile qemu \
    --feature probe --feature probe_render \
    --llvm-bin /usr/bin -o /tmp/probe.bin
```

`--feature probe` включает режим пробника; `--feature probe_<имя>` выбирает
ровно одну программу из `probes/dispatch.luch`. Список имён: `probe_m0`,
`probe_actors`, `probe_assets`, `probe_blockmap`, `probe_door`, `probe_exit`,
`probe_key`, `probe_map`, `probe_player`, `probe_render`, `probe_video`, `probe_stream`,
`probe_hud`, `probe_walk`, `probe_walls`, `probe_weapon`. Без конкретного `probe_*` имя `probe` не разрешится; два
конкретных пробника дают конфликт псевдонима.

`probe_walls` — эталонный пробник стен: четыре 32-битных слова tape
(`x`, `y`, `angle`, `map_index`, little-endian по адресу `0x10000000`)
задают камеру и карту. `test_reference.sh` загружает tape и сравнивает
кадр с Python-oracle; без загруженной tape все четыре слова нулевые.

Игровые сборки добавляют `not(feature = "probe")` к выбранному входу, поэтому
`--feature probe` не тащит `entry_qemu`/`entry_flash`.

## Тесты

Из `tests/`; `COMPILER` (или `LUCH`) указывает на `luch`:

```bash
COMPILER=../../../compiler/dist/linux/luch/bin/luch sh test_runtime.sh
```

| Скрипт | Что проверяет |
|---|---|
| `test_probe.sh`, `test_assets_qemu.sh` | M0/QEMU, контейнер ассетов |
| `test_runtime.sh` | совпадение QEMU и host-кадра |
| `test_render.sh`, `test_reference.sh` | рендер и эталонные камеры |
| `test_hud.sh` | подписи H/A/B, промежутки и границы HUD |
| `test_weapon_state.sh` | кадры, вспышки, свет, смена и сброс оружия |
| `test_weapon_render.sh` | геометрия, клип над HUD, вспышка, детерминизм |
| `test_determinism.sh` | повторяемость кадра |
| `test_m4.sh`, `test_keys.sh`, `test_map.sh` | движение, двери, ключ, blockmap |
| `test_doors.sh`, `test_exit.sh` | дверь special 1 и exit-переключатель |
| `test_flash_build.sh`, `test_flash_image.py`, `test_board_capture.py` | flash-профиль, register pins, combined image, SHA-256 и CCM parser |
| `test_specials.sh` | лифт 62/88, floor 36, damage, GR 46, scroll 48, donut 9, secret, transition |
| `test_size.sh`, `test_perf.sh` | 2 MiB flash, data+bss, скорость |
| `test_walk.sh`, `test_walkthrough.sh` | M6: E1M1/E1M2 от spawn до exit на радиусе 16 |
| `test_video.sh` | запись 8 кадров QEMU → GIF, проверка буфера и размеров |
| `test_stream.sh` | 8 кадров полного прохода через gdb → MP4 |

`test_walk*` проходят: 2 уровня, 3336 тиков, конец `(-311,2337)`. P1
реализует двери 1/28/31/103/46, лифты 62/88, пол 36, donut 9, scroll 48,
урон/свет/секреты, раздельные патроны, HUD и переход E1M1→E1M2; снаряды
imp/rocket/plasma летят без спрайтов. Маршрут
строится `tools/route.py`; при изменении карт или правил движения:

```bash
# regenerate
python3 tools/route.py --out src/route.luch
# validate an existing route
python3 tools/route.py --check
```

В `compiler/src/test` Doom-специфичных тестов нет: walkthrough проверяется
только `test_walkthrough.sh`.
## QEMU TCG-профиль

Для относительной оценки работы ARM-кода без платы используется QEMU TCG
plugin: он считает исполненные guest-инструкции, translation blocks, loads и
stores. Нужны C compiler, `pkg-config glib-2.0`, QEMU с поддержкой plugins и
LLVM `llvm-addr2line`.

Команды ниже выполняются из каталога `examples/doom`:

```bash
python3 tests/test_qemu_perf.py
python3 tools/qemu_perf.py --workload render --repeat 4
python3 tools/qemu_perf.py --workload stream --frames 16
python3 tools/qemu_perf.py --workload stream --frames 256
```

Отчёты пишутся в локальный gitignored-каталог `build/qemu-perf/` вместе с
SHA-256 образов, финальным кадром и top-32 hot blocks. Это динамическая работа
гостя, а не циклы STM32F427 или FPS: QEMU не моделирует I2C/SSD1306, flash wait
states, ART/cache и DWT. Wall-clock время QEMU под плагином не используется.
`test_qemu_perf.py` проверяет render/stream paths, schema/symbols, свежесть
отчёта, malformed/truncated dumps и короткий stream frame limit. Полный rendered
route снимается отдельно:

```bash
python3 tools/capture_stream.py --frames 3336 --keep-raw --format mp4
```

Текущая flat-span оптимизация объединяет до восьми вертикальных flat/sky
пикселей в один page RMW. Последние before/after отчёты —
`build/qemu-perf/flat-span-before-*` и `flat-span-after-*`; это по-прежнему
относительная работа гостя, не F427 cycles или board FPS.


## Снимки экрана

`tools/capture_frames.py` собирает `probe_render`, передаёт камере tape
`(x, y, angle, map, repeat, style, contrast, brightness, focal)`, забирает
из QEMU CCM-кадр `0x10008000` (128×64, 1 бит) и сохраняет PNG. PNG — только
представление; исходный кадр остаётся 1-битным. Скрипт использует
стандартную библиотеку Python, без Pillow и ImageMagick.

```bash
python3 tools/capture_frames.py
python3 tools/capture_frames.py --scene e1m1-spawn --scale 1
```

Сцены: `e1m1-spawn`, `e1m1-room`, `e1m1-exit`, `e1m2-spawn`, `e1m2-room`.
По умолчанию PNG масштабируется ×4; `--scale 1` даёт точные 128×64.
Результат пишется в `captures/`, каталог в `.gitignore` и не коммитится.

### Лаборатория читаемости

`tools/readability_lab.py` прогоняет одну и ту же сцену через варианты
рендера и складывает 1×/4× PNG, `index.html` и `report.{md,json}` в
`captures/readability-lab/`. Варианты A–H задают стиль, контраст, яркость и
фокусное расстояние; параметры пробрасываются через tape, без пересборки
прошивки.

```bash
python3 tools/readability_lab.py
python3 tools/readability_lab.py --variant D-contrast --scene e1m1-room
```

Параметры: `--style` (биты стиля), `--contrast` (1/16, 16 = без изменений),
`--brightness` (смещение), `--focal` (0 = `fixed.FOCAL`). По умолчанию
включён вариант H: плоские тона пола/потолка, контраст 20/16 и глубинные
тона стен; `--style 16` возвращает прежний рендер.

## Видео

`tools/capture_video.py` делает короткий клип из настоящего QEMU: `probe_video`
записывает 12 кадров по 1024 байта в SRAM `0x2001C000`, один `pmemsave`
забирает буфер, а `ffmpeg` кодирует GIF/MP4. Один запуск QEMU на клип; при
15 fps это 0,8 секунды.

```bash
python3 tools/capture_video.py --scene e1m1-spawn --format both
python3 tools/capture_video.py --scene e1m2-key --start-tick 600
```

| Сцена | Карта | `--start-tick` |
|---|---|---|
| `e1m1-spawn` | E1M1 | 0 |
| `e1m1-exit` | E1M1 | 600 |
| `e1m2-key` | E1M2 | 600 |
| `e1m2-exit` | E1M2 | 1600 |

`--frames 1..12`, `--stride` задаёт прореживание, `--start-tick` — начало
сегмента. Стартовый тик должен оставлять в маршруте не меньше `frames * stride`
тиков; иначе `probe_video` завершится ошибкой. Файлы пишутся в `captures/` и
не коммитятся.

### Полный проход E1M1 → E1M2

`tools/capture_stream.py` снимает весь маршрут (3336 тиков, ~222 с при 15 Hz)
без буфера в SRAM. `probe_stream` рендерит кадр каждый тик и пишет счётчик в
`0x10008410`; QEMU запускается с `-S`, gdb ставит hardware watchpoint на этот
счётчик, после каждого срабатывания читает 1024 байта из `0x10008000` и
продолжает выполнение. Один запуск QEMU, 3336 кадров, без переполнения
памяти.

```bash
python3 tools/capture_stream.py --frames 3336 --format mp4
python3 tools/capture_stream.py --frames 3336 --format both  # + GIF, тяжело
```

`--fps` по умолчанию 15, `--scale 4` даёт 512×256, `--keep-raw` сохраняет
raw-поток. Нужен `gdb` с поддержкой ARM; путь задаётся `--gdb`. Выход:
`captures/full-walkthrough.mp4`, каталог в `.gitignore`.

## Раскладка

```
src/main.luch              выбор входа по профилю/feature
src/entry_qemu.luch        tape loop, pub fn run
src/entry_flash.luch       клавиатура/OLED, pub fn run
src/platform_qemu.luch     MMIO QEMU
src/platform_flash.luch    I2C/SSD1306/клавиатура
src/probes/dispatch.luch   cfg-выбор пробника
src/probes/probe_*.luch    диагностические программы
src/*.luch                 общий движок
assets/doom_assets.bin     контейнер ассетов
BOARD_RUN.md              аппаратный запуск, recovery и T-13
tools/build_flash_image.py  firmware + assets в один flash-образ
tools/board_capture.py   CCM/DWT capture с реальной платы
```
