# T-20261127-doom-qemu-perf — TCG-профиль и CPU-оптимизация Doom без платы

- **Status:** in-progress
- **Spec:** R-DOOM-1
- **Parent:** T-20261126-doom-board-perf
- **Blocked by:** — для QEMU-части; финальная board-приёмка требует SDK-1.1M
- **Model:** opencode-go/hungerg-free

## Goal

Построить воспроизводимый профиль CPU-работы Doom в QEMU и использовать его
для поведенчески нейтральных оптимизаций рендера. Основной результат —
снижение динамической работы ARM-кода на фиксированных workload, а не
предположение о FPS STM32F427.

QEMU остаётся функциональным стендом и относительным измерителем. Wall-clock
время QEMU, `-icount` и host `test_perf.sh` не считаются циклами целевой платы.

## Baseline и ограничения

- Ветка на момент планирования: `feature/doom-port`, HEAD `e3b7c43`.
- QEMU 11.1.3, `netduinoplus2`/STM32F405; LLVM 23.1.5.
- Ассеты: `examples/doom/assets/doom_assets.bin`, 436,014 B.
- Последний board capture `f9410d05…`: 14.51 FPS, средний кадр ≈68.9 ms,
  flush 25.32 ms; источник — `research/doom-board-run-2026-11-26.md`.
- QEMU не моделирует I2C, SSD1306, flash wait states, cache/ART и DWT.
- `probe_walk`/`test_walkthrough.sh` проверяют игровой маршрут, но не рендерят
  каждый кадр. Для performance-регрессии нужен `probe_stream`.
- Кадр, HUD, игровая логика, rounding и live sector state меняться не должны.

## План

### 0. Зафиксировать воспроизводимый baseline

- [ ] На начале исполнения записать HEAD, версии QEMU/LLVM/компилятора и
  SHA-256 firmware, ELF и asset pack.
- [ ] Прогонить `test_render.sh`, `test_reference.sh`, `test_runtime.sh`,
  `test_determinism.sh`, `test_doors.sh`, `test_walkthrough.sh`,
  `test_flash_build.sh`, `test_size.sh`.
- [ ] Сохранить эталонные frame hashes, итог маршрута и размеры образа.
- [ ] Записать baseline в `research/doom-qemu-perf-baseline.md`.

### 1. Добавить минимальный TCG-профилировщик

- [ ] Добавить `examples/doom/tools/tcg_perf.c`: исполненные guest-инструкции,
  исполненные translation blocks, loads и stores; машинно-читаемый отчёт.
- [ ] Начать с агрегированных счётчиков. PC/symbol breakdown включать только
  для короткого workload, чтобы не менять картину большим overhead.
- [ ] Переиспользовать `compiler/runtime/tests/qemu_probe.py`: добавить
  повторяемый pass-through `--qemu-arg` для `-plugin`, а не второй launcher.
- [ ] Добавить `examples/doom/tools/qemu_perf.py`: сборка/запуск пробника,
  запуск QEMU с плагином, сбор отчёта и ELF-symbol attribution.
- [ ] Явно отделить guest instruction/memory counts от host wall time.

### 2. Проверить сам профилировщик

- [ ] На `probe_render` сравнить repeat=1 и repeat=2: дополнительная итерация
  должна давать положительную детерминированную прибавку счётчиков.
- [ ] Два одинаковых запуска обязаны дать побитово одинаковый отчёт.
- [ ] Проверить, что счётчики исполнения инструкций соответствуют динамически
  исполненным инструкциям, а не числу инструкций в translation block.
- [ ] Добавить узкий `test_tcg_perf.py`/`test_qemu_perf.sh` на эти свойства.

### 3. Определить фиксированные workload и снять профиль

- [ ] Render workload: четыре камеры из `test_render.py`, фиксированное число
  повторов на камеру; отдельно стены, спрайты и пол/потолок.
- [ ] Gameplay workload: детерминированные первые 256 кадров `probe_stream`;
  финальный прогон — полный rendered route E1M1→E1M2.
- [ ] При необходимости добавить `probe_stream` необязательный frame limit из
  tape; значение по умолчанию сохраняет полный проход.
- [ ] Для каждого workload сохранять counters, final frame SHA-256, state,
  route index, player x/y и число кадров.
- [ ] Построить hot PC/symbol table и выбрать 3 кандидата по измеренному вкладу.

### 4. Оптимизировать только подтверждённые hot paths

Порядок — ориентир, окончательный порядок определяет профиль:

1. Запись пикселей: уменьшить volatile read-modify-write в `platform.plot`,
   если профиль подтверждает стоимость.
2. Спрайты: убрать оставшиеся деления в колонках/строках фиксированной точкой
   с тем же floor rounding.
3. Пол/потолок: вынести инвариантные расчёты тона из пиксельного цикла, не
   ломая live ceiling/floor/light.
4. Очистка framebuffer/ZBUF: уменьшить работу только если она входит в top cost.
5. Стеновые полосы не переделывать без новых данных: деление уже удалено.

- [ ] Каждую accepted-правку делать отдельным атомарным коммитом.
- [ ] До/после снимать одинаковые TCG metrics и frame/state hashes.
- [ ] Отклонять правку при росте работы без измеримого выигрыша или при
  изменении изображения/состояния.
- [ ] Не использовать host milliseconds как единственное доказательство.

### 5. Регрессия и полный rendered route

После каждой правки:

- [ ] `test_render.sh`, `test_reference.sh`, `test_runtime.sh`,
  `test_determinism.sh`, `test_doors.sh`.
- [ ] `test_walkthrough.sh`: 2 уровня, 3336 тиков, конец `(-311,2337)`.
- [ ] `test_size.sh`, `test_flash_build.sh`; firmware ≤ `0x40000`,
  data+bss < 192 KiB.
- [ ] Повторить зафиксированные TCG workload.

После последней правки:

- [ ] Прогнать полный `probe_stream` E1M1→E1M2 с рендером каждого кадра.
- [ ] Сравнить финальное состояние и все сохранённые frame hashes с baseline.
- [ ] Проверить flash combined image и SHA-256 sidecar.

### 6. Отчёт и документирование

- [ ] `research/doom-qemu-perf-2026-11-27.md`: baseline/after counters,
  hot spots, принятые и отклонённые варианты, хеши, версии, команды.
- [ ] `examples/doom/README.md`: как запускать TCG-профиль и что он измеряет.
- [ ] Changelog `specs/2026-11-25-doom-port.md` — в коммите каждой принятой
  оптимизации; локально пересобрать `specs/INDEX.md`.
- [ ] Обновить статус этой задачи и `knowledge-base/doom-status.md`.
- [ ] Не записывать QEMU instruction count как FPS или циклы F427.

## Метрики приёмки

- Основная: динамическое число исполненных ARM-инструкций на каждом workload.
- Дополнительные: loads/stores, executed TB, hot symbols, доля делений.
- Корректность: точное равенство frame/state hashes и существующих oracle/golden
  проверок.
- Ресурсы: firmware, data+bss и combined image остаются в бюджете.
- Итог: принятая оптимизация даёт измеримое снижение работы на render-heavy
  workload без регрессии остальных workload.

## DoD

- [ ] TCG-профилировщик воспроизводим и покрыт узким self-test.
- [ ] Baseline и after отчёты привязаны к хешам образов и версиям инструментов.
- [ ] Hot spots определены измерением, а не только чтением исходников.
- [ ] Реализован хотя бы один подтверждённый выигрыш; отклонённые варианты
  имеют замеры и причину отказа.
- [ ] Кадры, игровое состояние и полный rendered route не изменились.
- [ ] Все перечисленные focused gates зелёные.
- [ ] Отчёт явно отделяет QEMU relative metrics от board FPS/cycles.

## Non-goals

- Cycle-accurate модель F427, Renode или собственный SSD1306/I2C simulator.
- Оптимизация I2C/OLED и утверждение целевого FPS без платы.
- Изменение визуального стиля, разрешения, игровой логики или fixed timestep.
- Ускорение за счёт сокращения ассетов или narrower test coverage.

## Риски

- **Plugin overhead искажает wall time.** Wall time под плагином не используется;
  symbol-level сбор сокращается до коротких workload.
- **Меньше инструкций не гарантирует меньше циклов F427.** Cache, ART и память
  подтверждаются только на плате; QEMU результат называется relative.
- **Ложное покрытие рендера.** `probe_walk` не заменяет `probe_stream`.
- **Оптимизация меняет rounding/live state.** Обязательны exact frame hashes,
  `test_reference.sh` и `test_doors.sh`.

## Аппаратное продолжение

После появления SDK-1.1M повторить приёмку из
`T-20261126-doom-board-perf`: manual capture, autopilot 450 s, warm reset,
400 kHz и нулевые I2C errors. До этого QEMU-задача не объявляет board acceptance
закрытым.

## Результат

TCG-профилировщик реализован; self-test повторяемости прошёл. Baseline снят
для четырёх камер и первых 16 кадров `probe_stream`. Измеренный hot path
`fill_column` оптимизирован: guest instructions снизились на 15.13–19.74% на
камерах и на 16.05% на первых 16 кадрах маршрута. Кадры и полный rendered
route из 3336 кадров побитово совпадают с baseline. Полный отчёт —
`research/doom-qemu-perf-2026-11-27.md`.
