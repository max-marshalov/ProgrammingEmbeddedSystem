# T-20261127-doom-flat-span — байтовый span-рендер flat columns

- **Status:** done
- **Spec:** R-DOOM-1
- **Parent:** T-20261127-doom-qemu-perf
- **Blocked by:** — для QEMU-части; board-приёмка требует SDK-1.1M
- **Model:** opencode-go/hungerg-free

## Goal

Сократить volatile read-modify-write framebuffer в `fill_column`: вместо одного
`platform.plot` на пиксель выполнять один байтовый RMW на вертикальную группу
до восьми пикселей. Изображение, HUD, игровое состояние, rounding и live sector
ceiling/floor/light должны остаться побитово прежними.

QEMU измеряет относительную динамическую работу ARM-кода. Задача не утверждает
FPS STM32F427 и не включает I2C/OLED или board pipeline.

## Baseline

- Ветка: `perf/doom-qemu-perf`, HEAD `5d96f6e`.
- До span-правки `fill_column` остаётся доминирующим hot path: его top-32 блоки
  дают 28,778,991 из 58,394,390 guest instructions на 16 gameplay-кадрах.
- Последний полный rendered route: 3336 кадров, SHA-256
  `ce3321c80860c4a5c3c2719e024512779f917a5f2027338965aa481509caae98`.
- Firmware 74,784 B; assets 436,014 B; data+bss 33,508 B.
- Источники: `research/doom-qemu-perf-2026-11-27.md` и focused tests; локальные
  отчёты под `examples/doom/build/qemu-perf/` воспроизводятся командами ниже
  и не являются tracked evidence.

## Целевой дизайн

1. Добавить в обе платформы одинаковый API
   `pub fn plot_page(x: i32, page: i32, set_bits: u8, clear_bits: u8)`.
   - Адрес: `FRAME_BASE + page * 128 + x`.
   - Семантика: `(old & ~clear_bits) | set_bits`.
   - Вызывающий код гарантирует `set_bits & clear_bits == 0`; маски содержат
     только валидные строки страницы.
   - Нулевые маски не выполняют RMW; `x` и `page` проверяются по границам.
   - `platform.plot` остаётся для HUD и точечной отрисовки.
2. В `fill_column` разбивать ceiling/floor spans по границам страниц framebuffer.
   Для каждой группы до восьми строк:
   - вычислить set/clear masks теми же `flat_on`/`sky_at`, dithering и rounding;
   - вызвать `plot_page` один раз;
   - обновить ZBUF только для тех же flat-пикселей и в том же порядке.
3. ZBUF остаётся row-major `y * 128 + x`; вертикальные записи ZBUF страйдированы
   и не считаются непрерывными. Смена layout ZBUF не входит в задачу.
4. Сохранить live reads `map.ceiling_height`, `map.floor_height` и
   `map.sector_light`, а также ранее вынесенные tone/light/threshold расчёты.
5. Частичные группы у границ экрана и spans используют маски только валидных
   битов. `clear_bits` обязателен там, где `flat_on`/`sky_at` возвращают false:
   это сохраняет очистку ранее нарисованных пикселей.

## План

1. [x] Зафиксировать baseline на текущем HEAD: четыре render-камеры, 16/256
   gameplay-кадров, frame/state hashes, полный raw route, размеры образа и ELF.
2. [x] Добавить `plot_page` в `examples/doom/src/platform_qemu.luch` и
   `examples/doom/src/platform_flash.luch`; проверить идентичную семантику на
   пустых, полных, частичных и перекрывающихся historical framebuffer masks.
3. [x] Перевести только flat/sky часть `fill_column` на page-aligned byte spans;
   сохранить per-pixel ZBUF updates, wall/sprite/HUD paths и существующий `plot`.
4. [x] Прогнать exact-output gates: `test_render.sh`, `test_reference.sh`,
   `test_runtime.sh`, `test_determinism.sh`, `test_doors.sh`, `test_hud.sh`.
5. [x] Снять те же TCG-метрики и hot-symbol breakdown; принять только измеримое
   снижение instructions без роста loads/stores на всех четырёх камерах и
   gameplay workloads. Иначе откатить или пересмотреть реализацию.
6. [x] Прогнать `test_walkthrough.sh`, `test_size.sh`, `test_flash_build.sh`,
   `test_flash_image.py`; сохранить и побитово сравнить полный 3336-кадровый raw
   stream с baseline.
7. [x] Оформить принятую правку отдельным атомарным коммитом с changelog
   R-DOOM-1, отчётом в `research/`, статусом задачи и локально пересобранными
   индексами.

## Команды измерений

```bash
cd examples/doom
python3 tools/qemu_perf.py --workload render --repeat 4
python3 tools/qemu_perf.py --workload stream --frames 16
python3 tools/qemu_perf.py --workload stream --frames 256
python3 tools/capture_stream.py --frames 3336 --format mp4 --keep-raw --out-dir build/qemu-perf/flat-span-full
```

## Acceptance

- Все существующие frame hashes, sprite pixels, door golden и diagnostics
  совпадают с baseline.
- Полный raw route E1M1→E1M2 совпадает побитово и имеет baseline SHA-256.
- Guest instructions снижаются на каждой из четырёх камер и на 16/256 gameplay
  workload; loads и stores не растут.
- Firmware ≤ `0x40000`; data+bss < 192 KiB; combined image и sidecar проходят.
- `test_walkthrough.sh` завершает оба уровня, 3336 тиков, конец `(-311,2337)`.
- Отчёт явно называет QEMU counts относительными, а board FPS — непроверенным.

## Non-goals

- Front-to-back BSP и ранний Z-reject.
- Wall band spans, sprite single-pass и HUD batching.
- Переход ZBUF в column-major layout или epoch clearing.
- Изменение разрешения, стиля, игровой логики, fixed timestep или ассетов.
- I2C/SSD1306/DMA/double-buffer оптимизации.

## Риски и откат

- **Маска не очищает старые биты.** Exact render/door/full-route проверки; при
  несовпадении откатить коммит как единое целое.
- **Частичная страница выходит за строки.** Те же clipping-проверки, что у
  `plot`, плюс кадры на верхней/нижней границе viewport.
- **ZBUF расходится с framebuffer.** Обновлять ZBUF на тех же flat-пикселях;
  проверить reference/wall occlusion и полный маршрут.
- **Меньше QEMU instructions, но больше F427 cycles.** Не делать board-claim;
  после появления SDK-1.1M повторить DWT/fps-приёмку из board-performance task.
- **Рост кода не окупается.** Сравнить hot breakdown, firmware/data sizes и
  counters; при отсутствии выигрыша не принимать оптимизацию.

## Результат

Принято 2026-11-27. `plot_page` объединяет flat/sky spans до восьми строк в
один байтовый RMW; ZBUF и live sector state сохранены. Guest instructions
снизились на 6.43–7.86% по камерам, 6.26% на 16 кадрах и 5.81% на 256;
loads/stores не растут. Референсные кадры, door golden и полный raw route из
3336 кадров побитово совпадают. Firmware 74,976 B, assets 436,014 B,
data+bss 33,508 B. Firmware дополняется до 262,144 B, поэтому combined остаётся
698,158 B; SHA-256 combined —
`338e85e21a27a121184f6fc0ca9ad1fbef4e17eef6fe453803fabc6add38bd44`.
Sidecar проверен, все focused gates проходят. Board FPS не измерялся и не
утверждается. Полный отчёт — `research/doom-qemu-perf-2026-11-27.md`.
