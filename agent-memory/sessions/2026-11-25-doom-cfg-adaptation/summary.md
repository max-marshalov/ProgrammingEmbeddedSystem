# Summary

## Status

Done. R-CFG-2 and the Doom cfg migration are implemented, tested, and committed.

## Work Completed

- Изучены R-CFG-1/EXT-CFG-1, `Cfg.kt`/`Compiler.kt`/`ModuleResolver.kt`,
  порт Doom, тесты, статус M0–M7.
- R-CFG-2: `ModuleResolver` фильтрует каждый импортированный модуль после
  `Frontend.parse`; `CfgTest` проверяет cfg-импорты в модуле и путь
  диагностики. Коммит `05d6681`.
- Doom: один `src/main.luch`; `entry_qemu`/`entry_flash` и
  `platform_qemu`/`platform_flash` выбираются профилем; probes вынесены в
  `src/probes/` и выбираются `--feature probe --feature probe_<name>`;
  все 92 symlink удалены. Тесты переведены на `src/main.luch`;
  `test_reference.py` больше не перезаписывает корневой `main.luch`.
  Коммит `58516ef`.
- Документация: Doom README, `compiler/README.md`, `knowledge-base/doom-status.md`,
  R-CFG-2/R-DOOM-2, task и changelog R-DOOM-1. Коммит `0bbb43c`.
- Prompt заархивирован: `prompts/2026-11-25/130650-edbfa2b73546.md`.

## Verification

- `mvn -q test -Dtest='!DoomExampleTest'` — зелёный (285 тестов, 70 skipped).
- `CfgTest`, `DoomCfgTest`, `ModuleCheckerTest`, `ModuleCliTest` — зелёные.
- Doom tests: `test_probe`, `test_assets_qemu`, `test_runtime`,
  `test_render`, `test_reference`, `test_determinism`, `test_m4`,
  `test_keys`, `test_map`, `test_size`, `test_perf` — зелёные.
  `test_walk` / `test_walkthrough` — известный M6-красный (state 4).
- `find examples/doom/src -type l` — 0; в HEAD нет symlink.
- IR: qemu-сборка содержит `entry_qemu`/`platform_qemu` и не содержит
  flash-кода; flash — наоборот; probe-сборка содержит только выбранный probe.

## Remaining Follow-Ups

- M5/M6 остаются открытыми блокерами порта; M6 walkthrough не входил в
  задачу и не маскировался.
- Аппаратная проверка flash-слоя всё ещё не выполнена.
- Три QEMU-скрипта теперь читают `COMPILER`/`LUCH`; при обновлении компилятора
  можно не пересобирать `compiler/dist`.
