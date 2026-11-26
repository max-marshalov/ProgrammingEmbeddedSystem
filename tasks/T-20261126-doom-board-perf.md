# T-20261126-doom-board-perf — оптимизированная сборка Doom и заливка на SDK-1.1M

- **Status:** done
- **Spec:** R-DOOM-1
- **Blocked by:** —
- **Model:** opencode-go/deepseek-v4.1-flash

## Description

Собрать новую оптимизированную версию порта Doom, залить её на подключённую
плату SDK-1.1M Type 427 и измерить принятие по R-DOOM-1. Текущая плата
работает на образе, собранном до перехода компилятора на `-Os`: измерено
2.823 FPS при `render=231.664 ms`, `flush=97.550 ms` (I2C откатился на
100 kHz после одного NACK), `total=348.396 ms`.

### Состояние на момент планирования

- Ветка `test/doom-board-bringup`, HEAD `8bae856`, рабочее дерево чистое.
- Плата подключена: FT2232 `0403:6010`,
  `/dev/serial/by-id/usb-LMT_Ltd._SDK_1.1M_Debugger-if01-port0 -> ttyUSB1`;
  OpenOCD 0.12.0, `gdb`, `qemu-system-arm`, LLVM 23.1.5, JDK 25 с
  `jpackage` доступны.
- Залитый образ: combined 698,158 B, SHA-256
  `18ff8e78fce177428230e75c13c8af5c355a1c2ed76c3e84e3d18565ae331863`;
  program/verify 126 s, readback 214.34 s.
- `examples/doom/build/doom-combined.bin` (698,158 B) собран в
  18:52 с app-image компилятора от 2026-11-25 18:14, то есть ещё с `-O0`;
  он **не залит** и как новая версия не годится.
- Коммит `362b9e6` перевёл program IR на общий `-Os` и добавил локальные
  AEABI helpers в `compiler/runtime/startup.c`. App-image не пересобран:
  копия `runtime/startup.c` внутри него не содержит `aeabi_*`.
  Хостовая проверка: 2.231 ms/кадр на `-O0` против 0.723 ms/кадр на `-Os`.
- Коммиты `8bae856` (кэш метаданных текстурных полос) и `53e526c`
  (тайминги сброса OLED) в залитый образ не входят.

## План

> Исторический план исполнения. Актуальный статус — в разделах «Результат»
> и «Review remediation»; следующие board-задачи перечислены там же.

### 0. Preflight

- Проверить инструменты, плату и recovery-образы:
  `00_identity` 3500 B SHA-256 `9362541…`, `09_flash_info` 6436 B
  SHA-256 `24219b1…`.
- Зафиксировать дату, UID и USB-топологию. UID платы
  (`003a00313039510a38303439`) отличается от стендовой записи; фабричный
  дамп отсутствует — не считать старые board-specific измерения
  применимыми, option bytes не трогать.

### 1. Пересобрать компилятор

- `mv compiler/dist/linux compiler/dist/linux-o0` (не удалять до успешной
  сборки: `build-app.sh` отказывается писать в существующий каталог).
- `sh compiler/tools/build-app.sh` из корня; при неудаче вернуть старый
  `dist` и разобраться с Maven/jpackage.
- Проверить, что новая app-image содержит `-Os` и `aeabi_*` в runtime;
  собрать один пробный firmware.

### 2. Пересобрать образ Doom и пройти гейты

Из `examples/doom/`:

```sh
$LUCH src/main.luch --profile flash --llvm-bin /usr/bin -o build/doom-flash.bin
python3 tools/build_flash_image.py --firmware build/doom-flash.bin \
    --assets assets/doom_assets.bin --out build/doom-combined.bin
(cd build && sha256sum -c doom-combined.bin.sha256)
```

Гейты до платы:

- `tests/test_perf.sh` — 0.67–0.80 ms/кадр на хосте (шум), фактические 0.697;
- `tests/test_size.sh` — firmware ≤ 0x40000, data+bss < 192 KiB;
- `tests/test_flash_build.sh`, `python3 tests/test_flash_image.py`;
- `tests/test_render.sh`, `tests/test_reference.sh`, `tests/test_runtime.sh`;
- `tests/test_walkthrough.sh` — E1M1/E1M2 в QEMU, 3336 тиков; это
  регрессия ARM-кодогенерации после смены `-O0` → `-Os`.

Записать новый размер firmware, data+bss и SHA-256 combined-образа.

### 3. Заливка (одна flash-операция на холодный запуск)

- Оператор делает cold power-cycle.
- Program + verify:
  `openocd -f experiments/sdk11m-probe/openocd/sdk11m-f427-safe-workarea.cfg -c "program build/doom-combined.bin 0x08000000 verify reset exit"`
  (ориентир 126 s).
- Readback — это debugger-read, не вторая flash-операция:
  `dump_image build/doom-readback.bin 0x08000000 $SIZE`, затем `cmp` и
  `sha256sum`.
- Любая ошибка: остановиться, cold power-cycle, восстановить `00_identity`
  тем же конфигом, сохранить точный текст ошибки. Не повторять program в
  той же сессии питания.

### 4. Первое измерение и приёмка

- Cold boot, убедиться в видимом изображении на OLED.
- `python3 tools/board_capture.py --mode manual --seconds 20 --out captures/manual-os`
  (оператор нажимает 2/4/6/8/5/0). Требовать `state=1`, `error=0`,
  растущий счётчик кадров, изменение `last_input`, `i2c_speed_hz=400000`,
  `i2c_nack=0`, плюс per-stage cycles и FPS.
- Autopilot только при FPS ≥ 10 (иначе 3336 тиков не влезают в 450 s):
  `--mode autopilot --map 0 --timeout 450`; ожидание `state=2`, `error=0`,
  `route_done=1`, `completed=2`.
- Порог приёмки: минимум 10 FPS, цель 15–24 FPS.

Оценка после `-Os` и 400 kHz — только вывод, не факт: render ≈ 75–80 ms,
flush ≈ 24–27 ms, итого ≈ 108 ms ≈ 9 FPS, то есть порог 10 FPS может
потребовать шага 5.

### 5. Оптимизация по измерению (если FPS ниже порога)

Порядок по ожидаемому вкладу:

1. I2C/OLED: добиться устойчивых 400 kHz и `i2c_nack=0` (тайминги сброса
   1/2/10 ms уже в `53e526c`, но на плате не подтверждены); убрать причину
   стартового NACK. Потенциал ~70 ms/кадр.
2. Стеновые полосы: убрать деление `(((y - ytop) * th) / span)` из цикла
   по пикселям, заменить инкрементом фиксированной точки на строку;
   hoist `shade >> 4` и `dither` в порог на строку.
3. Запись кадра: `platform.plot` делает volatile read-modify-write на каждый
   пиксель, а 8 соседних строк делят один байт — накапливать маску страницы
   и писать байт один раз.
4. Пол/потолок: `flat_on` пересчитывает `adjust_light` на пиксель; считать
   тон на колонку/страницу.
5. Спрайты: заменить деление `((ptop + r) * h) / sh` на шаг фиксированной
   точки; проверять ZBUF на пост, а не на пиксель.
6. Мелочи: очистка ZBUF/кадра.

Каждый шаг: `test_perf.sh`, побайтовое равенство кадра в
`test_render.sh`/`test_reference.sh`, затем board capture; отдельный
коммит и запись в changelog спеки. Вывод кадра менять нельзя.

### 6. Документация

- `research/doom-board-run-<date>.md`: команды, хеши, размеры, все
  per-stage cycles, FPS, точные ошибки.
- Changelog `specs/2026-11-25-doom-port.md`.
- `knowledge-base/doom-status.md`: статус блокеров.
- Conventional Commits на английском.

## DoD

- Компилятор пересобран из HEAD; Doom-образ собран с `-Os`, размер и
  SHA-256 записаны.
- Гейты шага 2 зелёные; `test_walkthrough.sh` проходит 2 уровня.
- Образ залит одной flash-операцией после cold boot, verify и readback
  совпали побайтно и по SHA-256.
- Manual capture: `state=1`, `error=0`, `i2c_speed_hz=400000`,
  `i2c_nack=0`, FPS ≥ 10; цель 15–24 зафиксирована как есть.
- Autopilot map 0: `state=2`, `error=0`, `route_done=1`, `completed=2`
  в пределах 450 s.
- Warm reset повторяет manual-результат; нет HardFault, reset loop и
  зависания I2C.
- Результаты и changelog записаны; коммиты атомарные.

> DoD закрыт на образе `758dda4b…`. Для `f9410d05…` autopilot и warm reset
> не сняты — см. «Review remediation».

## Acceptance на плате (из BOARD_RUN.md)

- OLED: полный кадр 128×64, правильная ориентация, без полос.
- Клавиатура: все 12 клавиш, включая `5` fire и `0` use; две клавиши
  одновременно.
- I2C: счётчики NACK/timeout/bus остаются нулевыми на 400 kHz.
- Тайминги: средний FPS и циклы последнего кадра по стадиям.
- Если 400 kHz нестабилен, зафиксировать `i2c_speed_hz=100000` и считать
  цель по времени кадра невыполненной.

## Риски и восстановление

- Одна flash-операция на холодный запуск: T-13 не воспроизведён 3/3 на
  этой плате, но правило остаётся. Program только через
  `sdk11m-f427-safe-workarea.cfg` (100 kHz, work area `0x20008000`).
- Любой сбой program: cold boot → `00_identity` recovery → запись ошибки;
  не писать option bytes.
- `-Os` может вскрыть баг кодогенерации: QEMU walkthrough — гейт до
  заливки; при падении не заливать.
- Пересборка компилятора требует Maven-зависимостей и `jpackage`; старый
  `dist` не удалять до успешной новой сборки.
- Ниже 10 FPS autopilot функционально не завершается за 450 s; не
  растягивать бюджет молча — сначала шаг 5.


## Результат

- Компилятор пересобран из HEAD: полный Maven verify зелёный; новая
  app-image содержит AEABI helpers и `-Os`, старый `dist` сохранён как
  `compiler/dist/linux-o0`. Добавлен link-тест `__aeabi_memcpy/memmove`.
- Образ: firmware 74,912 B, data+bss 33,508 B, combined 698,158 B,
  SHA-256 `758dda4b74dc57aa0e0a1be9ee1c69125533c48112d2c8c23916c1fbbae8065b`.
- Гейты: render 3435/2200/3388/1359, reference diff 0 бит, runtime
  QEMU/host identical, walkthrough 3336 тиков, flash build/size/flash-image
  зелёные.
- Заливка: одна операция после cold boot; обёртка зафиксировала 212.44 s
  для program/verify. Readback совпал побайтно и по SHA-256; его отдельное
  время не записано. Прежний readback того же размера занимал 214.34 s.
- Первый `-Os` захват упал на init (state=0, stage=4); причина — `-Os`
  вырезал цикл `wait_cycles`, reset OLED остался без задержек. Задержки
  переведены на `DWT_CYCCNT`; init идёт на 100 kHz, после инициализации
  шина поднимается до 400 kHz с `ssd1306_probe` и fallback только по
  провалу probe.
- Manual: state=1, error=0, 309 кадров за 20.12 s = 15.36 FPS,
  flush 25.32 ms, `i2c_speed_hz=400000`, NACK/timeout/bus = 0; оператор
  подтвердил кадр Doom на OLED.
- Autopilot map 0: state=2, error=0, route_done=1, completed=2,
  3336 кадров за 318.61 s (бюджет 450 s), 12 DWT wraps.
- Autopilot capture падал до запуска игры: watchpoint ставился после
  `monitor reset run`. Скрипт теперь делает `monitor reset halt` до
  watchpoint и `continue` со сброса; `test_board_capture.py` 6/6.
- Warm reset: `captures/manual-os3/capture.json` снят после
  `monitor reset run`: state=1, error=0, 309 кадров; autopilot — state=2.

## Review remediation (2026-11-26)

- `fill_column` переведён на live `map.ceiling_height`/`floor_height`/
  `sector_light`; добавлен pinned door-view кадр в `test_doors.sh`.
- Stage 5 выставляется после 400 kHz/probe/fallback; runbook и
  `test_flash_build.sh` обновлены.
- В runtime добавлены `__aeabi_memcpy{,4,8}` и `__aeabi_memmove{,4,8}`;
  `FirmwareBuilderTest` линкует все шесть символов.
- Хронология заливок разделена: `9edffeb3…` (первый `-Os`, неудачные init
  captures) и `758dda4b…` (второй cold boot, 15.36 FPS manual / 10.47 FPS
  autopilot).
- 15.36 FPS — среднее за 20 s с редким вводом; минимум 10 FPS выполнен,
  цель 15–24 для устойчивого прохождения не подтверждена.
- Keypad multi-touch остаётся waived оператором.
- После правок собран и залит образ `f9410d05…` (firmware 74,928 B);
  readback совпал. Manual `captures/manual-review`: 14.51 FPS, 400 kHz,
  NACK/timeout/bus = 0, stage=23.
- Autopilot и warm-reset для `f9410d05…` не сняты: оператор нажал RESET во
  время прогона, затем плату сдали; прогон остановлен. Числа выше относятся
  к `758dda4b…`.
- Следующие board-задачи для `f9410d05…`:
  1. `python3 tools/board_capture.py --mode autopilot --map 0 --timeout 450
     --out captures/autopilot-review`; приёмка: `state=2`, `error=0`,
     `route_done=1`, `completed=2` за 450 s.
  2. Warm-reset manual: `python3 tools/board_capture.py --mode manual
     --seconds 20 --out captures/manual-review-warm`; приёмка: `state=1`,
     `error=0`, 400 kHz, нулевые I2C-счётчики, кадры растут.
  3. Keypad multi-touch остаётся waived.
  Во время capture не нажимать RESET: это обнуляет маршрут и invalidates run.
