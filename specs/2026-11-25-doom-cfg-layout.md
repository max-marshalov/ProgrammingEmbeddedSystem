# R-DOOM-2: cfg-selected entry, platform, and probe layout

## Context

Порт Doom имеет два исполнения: QEMU `netduinoplus2` и flash-профиль
STM32F427, а также набор диагностических программ. Компилятор Luch
поддерживает `#[cfg(profile = "...")]` и `#[cfg(feature = "...")]`, в том
числе для импортированных модулей: неактивный импорт не разрешается
(R-CFG-2). Поэтому все исполнения собираются из одного дерева `src/`, а
различия описываются профилями и feature-флагами.

## Requirements

### R-DOOM-2.1. Единственный корень

`examples/doom/src/main.luch` — единственная точка входа. Она выбирает:

- игру QEMU: `profile = "qemu"`, `feature = "probe"` выключен;
- игру flash: `profile = "flash"`, `feature = "probe"` выключен;
- пробник: `feature = "probe"` и ровно один `feature = "probe_<name>"`.

Других `main.luch` в `src/` нет.

### R-DOOM-2.2. Входы игры

`entry_qemu.luch` и `entry_flash.luch` — модули с `pub fn run`, а не
отдельные программы. Каждый импортируется под своим профилем; игровые
ветки дополнительно закрыты `not(feature = "probe")`, чтобы включение
пробника не тянуло игру.

### R-DOOM-2.3. Пробники

Пробники лежат в `src/probes/probe_<name>.luch` и экспортируют
`pub fn run`. `src/probes/dispatch.luch` импортирует каждый пробник под
`feature = "probe_<name>"` и вызывает выбранный. `feature = "probe"`
включает диспетчер; без конкретного `probe_<name>` имя `probe` не
разрешается, два конкретных пробника дают конфликт псевдонима.

### R-DOOM-2.4. Одна копия общего кода

Общий движок, платформы и пробники существуют в одном экземпляре. Выбор
платформы и входа задаётся только cfg, без копий исходников:

```luch
#[cfg(profile = "flash")]
import platform_flash as platform;
#[cfg(not(profile = "flash"))]
import platform_qemu as platform;
```

Неактивный импорт не разрешается (R-CFG-2), поэтому на раннем этапе
qemu-сборка не требует наличия flash-платформы.

### R-DOOM-2.5. Тесты

Тесты компилируют `src/main.luch` с `--profile` и `--feature`:

- игра QEMU: `--profile qemu`;
- игра flash: `--profile flash`;
- пробник: `--profile qemu --feature probe --feature probe_<name>`.

Ни один тест не компилирует каталог пробника и не создаёт копию движка.

### R-DOOM-2.6. Граница компилятора

В `compiler/src/test` нет Doom-специфичных тестов. Компилятор проверяется
своим набором (`CfgTest`, `ModuleCheckerTest`, `ModuleCliTest` и т. д.);
приёмка примера живёт в `examples/doom/tests/`.

### R-DOOM-2.7. Эквивалентность

QEMU и flash делят весь код движка; различаются только entry- и
platform-модули. Поведение общего кода не зависит от профиля.

## Layout

```
src/main.luch              выбор входа по профилю/feature
src/entry_qemu.luch        tape loop, pub fn run
src/entry_flash.luch       клавиатура/OLED, pub fn run
src/platform_qemu.luch     MMIO QEMU
src/platform_flash.luch    I2C/SSD1306/клавиатура
src/probes/dispatch.luch   cfg-выбор пробника
src/probes/probe_*.luch    диагностические программы
src/*.luch                 общий движок
```

## Work order

1. M0: пробник компилятора и QEMU-загрузчик.
2. M1: конвертер WAD и контейнер ассетов.
3. M2: runtime, fixed point, чтение карты, asset-пробники.
4. M3: актёры, игрок, оружие, двери.
5. M4: BSP-рендер, HUD, игровой цикл QEMU.
6. M5: flash-платформа, route, walkthrough-инструменты.
7. M6: прохождение E1M1/E1M2.
8. M7: размер, производительность, flash-образ.

## Acceptance criteria

1. `src/main.luch` — единственный корень; другие `main.luch` отсутствуют.
2. QEMU-игра, flash-игра и каждый пробник собираются одной командой с
   `--profile`/`--feature`.
3. `src/` содержит один экземпляр каждого модуля; копий под QEMU/flash/probes
   нет.
4. Неактивные cfg-импорты не разрешаются; qemu-сборка не требует
   flash-модулей.
5. Тесты используют `src/main.luch`; каталоги пробников не компилируются.
6. В `compiler/` нет Doom-специфичных тестов.
7. Общий код qemu/flash побитово одинаков по поведению; различия — только
   entry/platform.

## Alternatives rejected

- **Деревья-копии под QEMU и flash.** Каждая копия устаревает отдельно, а
  сборка зависит от файловой системы, а не от cfg. Отклонено.
- **Отдельный корень на каждый пробник.** Дублирует зависимости и требует
  держать несколько `main`; вместо этого один диспетчер.
- **Kotlin-тест примера в `compiler/src/test`.** Связывает тесты
  компилятора с примером, требует WAD/QEMU и замедляет общий прогон.
  Приёмка примера остаётся в `examples/doom/tests/`.

## Verification

- Матрица сборки: qemu-игра, flash-игра, 12 пробников.
- `test_probe.sh`, `test_assets_qemu.sh`, `test_map.sh`, `test_runtime.sh`,
  `test_render.sh`, `test_reference.sh`, `test_determinism.sh`,
  `test_m4.sh`, `test_keys.sh`, `test_size.sh`, `test_perf.sh`,
  `test_walk.sh`, `test_walkthrough.sh`.
- `src/` содержит только `main.luch`, `entry_*.luch`, `platform_*.luch`,
  общий движок и `probes/`.

## Changelog

- 2026-11-25 — created — зафиксирована cfg-раскладка: один корень, входы и
  платформы по профилю, пробники по feature, без копий исходников.
