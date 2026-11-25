# Context

## Task

Спланировать адаптацию порта Doom в `examples/doom` к `#[cfg]`
после R-CFG-1. Код не менять: план, спеки, задача.

## Repo Facts

- Ветка `feature/doom-port`, 26 коммитов впереди `origin/main`, рабочее дерево
  чистое до планирования.
- R-CFG-1 (`specs/2026-11-25-conditional-compilation.md`) добавил
  `CfgFilter`, `--profile/--feature`; пилот `src/cfg_pilot/main.luch`.
- `CfgFilter` вызывается только для корня в `Compiler.kt:43`.
  `ModuleResolver` не фильтрует импортированные модули.
- Проверка: `engine.luch` с двумя cfg-импортами `platform_* as platform`
  даёт `DUPLICATE_MODULE_NAME` для qemu и flash. Это блокер.
- В `examples/doom/src` 15 подкаталогов и 92 symlink. `doom_flash`
  подменяет `platform_qemu.luch -> ../platform_flash.luch`.
- Текущий статус порта: M0–M4/M7 в основном зелёные; M5 partial, M6 FAIL
  (radius-16 walkthrough), `DoomExampleTest` известен красным.
- `compiler/dist/linux/luch` собран 04:38, до cfg; `target` jar свежий после
  локальной пересборки.

## Constraints

- `docs/` не трогать. EXT-CFG-1 остаётся `proposed`.
- `#[cfg]` только на top-level declarations, не на блоках/полях.
- Тесты Doom по умолчанию берут `compiler/dist`; три скрипта не читают
  `COMPILER`.
- M5/M6 не входят в эту задачу; не маскировать красные тесты.

## Active Decisions

- Сначала R-CFG-2 (фильтрация импортированных модулей), потом порт.
- Один `src/main.luch`; `entry_qemu.luch`/`entry_flash.luch`; probes в
  `src/probes/` + `dispatch.luch`; umbrella `--feature probe`.
- P1 (cfg-платформа) и P2 (переезд entry) — один коммит, иначе flash
  временно рисует в QEMU-адреса.

## Relevant Paths

- `specs/2026-11-25-cfg-imported-modules.md` — R-CFG-2.
- `specs/2026-11-25-doom-cfg-adaptation.md` — R-DOOM-2.
- `tasks/T-20261125-doom-cfg.md` — T-20261125-doom-cfg.
- `specs/2026-11-25-doom-port.md` — R-DOOM-1.
- `compiler/src/main/kotlin/luch/{Cfg,Compiler,ModuleResolver}.kt`.
- `examples/doom/src/`.
