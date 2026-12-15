# Summary

## Status

Реализация R-ZED-1 в `in-progress`: грамматика, запросы, расширение, LSP-прокси,
задачи и debug-конфиги созданы; Zed/GDB-проверки ждут внешнего окружения.

## Work Completed

- `specs/2026-12-06-zed-luch-extension.md` обновлён: approved, `zed-luch/`,
  LSP-прокси, GDB DAP, prerequisites и changelog.
- Грамматика `zed-luch/tree-sitter-luch/`: generate проходит, corpus 5/5;
  92/93 `.luch` разбираются, FAIL только намеренно невалидный
  `vscode-luch/test/invalid_main.luch`.
- Четыре запроса валидны; `tree-sitter query` проходит на
  `examples/f4discovery-debug-lab/main.luch`.
- `extension.toml`, `Cargo.toml`, `src/lib.rs`; Rust-шим запускает
  `zed-luch/server/proxy.js`.
- `zed-luch/server/{jsonrpc.js,proxy.js}`; Go to Definition работает без
  LSP-сервера; `node zed-luch/server/test/definition.test.js` зелёный.
- `.zed/tasks.json`, `.zed/debug.json`, `zed-luch/scripts/*.sh`,
  `zed-luch/README.md`, `.gitignore`.
- Task-файлы обновлены; `tasks/INDEX.md`, `specs/INDEX.md` перегенерированы.

## Final Available Checks (2026-12-15)

- `tree-sitter test` 5/5; `tree-sitter parse` 92/93 (ожидаемый invalid fixture);
  четыре query проходят.
- `node .../definition.test.js` 2/2; TOML/JSON и `bash -n` валидны.
- `git status -- docs/ vscode-luch/ vscode-luch-debug/` пуст.

## Current State

- Работает: `tree-sitter test`, `node ... definition.test.js`, `bash -n`,
  TOML/JSON parsing.
- Не проверено: `cargo`/Zed dev install, Zed UI, JAR/LLVM/QEMU/GDB/OpenOCD.
- Грамматика для dev extension должна быть закоммичена в `HEAD`; manifest
  содержит абсолютный `file://` текущего checkout.

## Remaining Follow-Ups

- `cargo check`/сборка WASM и `zed: install dev extension`.
- Проверить задачи и GDB attach на QEMU/OpenOCD.
- После проверки перевести задачи в `done` и закрыть verification.
- Spec: R-ZED-1; задачи: `tasks/T-20261206-zed-luch-*.md`.
