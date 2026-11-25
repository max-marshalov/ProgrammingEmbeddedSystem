# R-DOOM-2: Адаптация порта Doom к `#[cfg]`

Дата: 2026-11-25. Основание: [R-DOOM-1](2026-11-25-doom-port.md),
[EXT-CFG-1](extensions/EXT-CFG-1.md), [R-CFG-1](2026-11-25-conditional-compilation.md).
Предпосылка: [R-CFG-2](2026-11-25-cfg-imported-modules.md).

## Problem

Порт Doom работает, но дерево исходников дублирует движок под каждый вариант
сборки. В `examples/doom/src` 15 подкаталогов и 92 символические
ссылки. `doom_qemu/` и `doom_flash/` содержат почти одинаковый `main.luch`;
`doom_flash/platform_qemu.luch -> ../platform_flash.luch` скрывает, что модуль
на самом деле flash. Каждый `probe_*` каталог повторяет ссылки на общие
модули. Сборка и тесты кодируют путь (`src/doom_flash/main.luch`,
`src/probe_walk/main.luch`), поэтому вариант выбирается каталогом, а не
профилем.

`#[cfg]` уже умеет выбирать объявления до разрешения импортов в корне
(R-CFG-1, пилот `src/cfg_pilot/main.luch`, удалён при P1), но порт это не
использовал.
Препятствие — R-CFG-2: cfg в импортированных модулях тогда игнорировался.

## Goals

- Один общий набор модулей движка; QEMU и flash выбираются `--profile`.
- Ни одной символической ссылки под `examples/doom/src`.
- Один корневой `main.luch`; target-specific код — в отдельных модулях,
  которые подключаются cfg-импортом.
- Probe-программы выбираются `--feature`, а не каталогом.
- Поведение и результаты существующих тестов не меняются, кроме путей сборки.

## Non-goals

- Исправление M5/M6 (specials, HUD, radius-16 walkthrough); известные
  блокеры остаются.
- Новый геймплей, формат ассетов, аппаратная проверка.
- Блочный `#[cfg]`, `cfg_attr`, условные поля структур.
- Перенос `docs/language_spec.md`; расширение остаётся `proposed`.

## Target layout

```
examples/doom/src/
  main.luch                 # выбор entry по профилю/feature
  entry_qemu.luch           # tape loop, pub fn run()
  entry_flash.luch          # keypad/OLED loop, pub fn run()
  platform_qemu.luch
  platform_flash.luch
  asset.luch ... render.luch # общие модули
  debug.luch
  host.luch                 # IR fragment для host harness
  host_render.luch
  probes/
    dispatch.luch           # cfg-импорт выбранного пробника
    probe_m0.luch ... probe_walls.luch
```

`main.luch`:

```luch
#[cfg(all(profile = "qemu", not(feature = "probe")))]
import entry_qemu as entry;
#[cfg(all(profile = "flash", not(feature = "probe")))]
import entry_flash as entry;
#[cfg(feature = "probe")]
import probes.dispatch as probe;

#[cfg(all(any(profile = "qemu", profile = "flash"), not(feature = "probe")))]
fn main() { entry.run(); }
#[cfg(feature = "probe")]
fn main() { probe.run(); }
```

`entry_qemu.luch` импортирует `platform_qemu as platform`;
`entry_flash.luch` — `platform_flash as platform`. Общие модули:

```luch
#[cfg(profile = "flash")]
import platform_flash as platform;
#[cfg(not(profile = "flash"))]
import platform_qemu as platform;
```

`not(profile = "flash")` включает host и qemu: host harness отображает те же
адреса CCM/assets, поэтому использует QEMU-платформу.

`probes/dispatch.luch`:

```luch
#[cfg(feature = "probe_m0")]
import probe_m0 as probe;
...
pub fn run() { probe.run(); }
```

Каждый `probes/probe_*.luch` — бывший `probe_*/main.luch`, `fn main` →
`pub fn run`. Импорты `asset`, `map`, ... разрешаются от `src/probes/` с
fallback на `src/` (R-MODULE-1; проверено текущей сборкой).

## Approach

P0. Реализовать R-CFG-2 и тесты; без этого P1/P3 не компилируются.

P1. В `render.luch`, `hud.luch`, `debug.luch` заменить
`import platform_qemu;` на cfg-пару с псевдонимом `platform`; заменить
`platform_qemu.` на `platform.`. `host_render.luch`: убрать неиспользуемый
`import platform_qemu;`.

P2. `doom_qemu/main.luch` → `entry_qemu.luch` (`fn main` → `pub fn run`,
`platform_qemu as platform`); `doom_flash/main.luch` → `entry_flash.luch`
(`platform_flash as platform`); создать `main.luch`; удалить `doom_qemu/`,
`doom_flash/`, их ссылки и `cfg_pilot/`. P1 и P2 входят в один коммит: без
общего `platform` flash-сборка рисовала бы в QEMU-адреса, а без переезда
входов общий движок не на что навесить.

P3. Перенести `probe_*/main.luch` в `src/probes/probe_*.luch`, переименовать
`main` → `run`; `src/probe/main.luch` → `probes/probe_m0.luch`; создать
`probes/dispatch.luch`; удалить `probe_*/`. Обновить все `tests/test_*.sh` и
`test_reference.py`: `--profile qemu --feature probe --feature probe_<name>`.

P4. Проверка: см. Verification.

P5. Документация: `examples/doom/README.md` (создать, если нет) с
новой матрицей сборки/тестов; `compiler/README.md` — cfg-фильтрация модулей;
`knowledge-base/doom-status.md` — новый layout; changelog R-DOOM-1.

## Verification

- `find examples/doom/src -type l` пусто.
- IR: `luch src/main.luch --profile qemu -o qemu.ll` содержит `entry_qemu` и
  не содержит `entry_flash`/`platform_flash`; `--profile flash` — наоборот.
  Общие имена вроде `tape_u32` не годятся: `platform_flash` экспортирует
  заглушку `tape_u32`, поэтому проверяются имена модулей/entry.
- Probe: `--profile qemu --feature probe --feature probe_render` содержит
  `probe_render` и не содержит `entry_qemu`.
- QEMU: `test_probe.sh`, `test_assets_qemu.sh`, `test_runtime.sh`,
  `test_render.sh`, `test_reference.sh`, `test_determinism.sh`, `test_m4.sh`,
  `test_keys.sh`, `test_map.sh`, `test_size.sh`, `test_perf.sh` — зелёные;
  `test_walk.sh` и `test_walkthrough.sh` остаются красными по M6 и
  фиксируются как известные.
- `mvn -q test -Dtest=CfgTest,ModuleExecutionTest`; полный `mvn test` —
  зелёный. Flash-образ собирает и измеряет `test_size.sh`; в
  `compiler/src/test` нет Doom-специфичных тестов.
- `test_assets_qemu.sh`, `test_probe.sh`, `test_runtime.sh` читают
  `COMPILER`/`LUCH`; при обновлении компилятора не нужно пересобирать
  `compiler/dist/linux/luch`.

## Acceptance criteria

1. В `src` нет symlink; `doom_qemu/`, `doom_flash/`, `probe_*/`, `cfg_pilot/`
   удалены.
2. Один `src/main.luch` компилируется для qemu и flash; IR содержит только
   выбранный entry/platform.
3. `--feature probe --feature probe_<name>` собирает ровно один probe и не
   содержит game entry.
4. Существующие QEMU/host тесты дают прежние результаты; M5/M6 не ухудшены.
5. `test_size.sh` проходит; flash image + assets < 2 MiB, data+bss < 160 KiB.
6. `mvn test` зелёный; в `compiler/src/test` нет Doom-специфичных тестов;
   `CfgTest` для импортированных модулей зелёный.
7. README порта описывает сборку/тесты по профилям и features; R-DOOM-1
   changelog обновлён.

## Risks

- `not(profile = "flash")` для host: host harness использует QEMU-адреса;
  это осознанно, иначе host_render не соберётся.
- Probe umbrella: `--feature probe` без конкретного probe даёт
  `UNKNOWN_MODULE_MEMBER`/`UNKNOWN_NAME`; два конкретных probe — duplicate
  alias. Задокументировать в README, не добавлять магию.
- Перенос entry может изменить размер IR/время компиляции; проверить
  `test_size.sh` и `test_perf.sh`.
- `doom_flash` не имеет перехода E1M1→E1M2 (M5); перенос не должен его
  имитировать. Сохранить текущее поведение и оставить блокер.
- M6-красный walkthrough фиксируется только `test_walk.sh`/
  `test_walkthrough.sh`; не маскировать его и не ослаблять проверки.

## Alternatives

- Оставить symlink-деревья — отклонено: 92 ссылки, скрытая подмена модуля.
- Один `main.luch` с обоими циклами и cfg на функциях — больше кода в корне,
  оба цикла в одном файле; отдельные entry-модули изолируют target-specific
  импорты.
- Копировать `main.luch`/модули — отклонено (исходная проблема).
- Выбор модуля по имени каталога — отклонено пользователем (EXT-CFG-1).

## Changelog

- 2026-11-25 — tests — Doom-специфичные тесты удалены из `compiler/src/test`
  (`DoomCfgTest`, `DoomExampleTest`); проверки остаются в
  `examples/doom/tests/`, cfg-покрытие — в `CfgTest`.
- 2026-11-25 — implemented — единый `src/main.luch`, cfg-выбор entry и
  платформы, probes в `src/probes/` через `--feature`, удалены 92 symlink.
  QEMU/host-тесты, `test_size.sh`, `test_perf.sh`, `CfgTest`, `DoomCfgTest`,
  `ModuleCheckerTest`, `ModuleCliTest` зелёные; `test_walk.sh`/walkthrough
  остаются известным M6-красным.
- 2026-11-25 — created — план адаптации: R-CFG-2, единый entry, cfg-платформа,
  probes через feature, удаление 92 symlink.
