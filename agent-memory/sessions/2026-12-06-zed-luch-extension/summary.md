# Summary

## Status

Реализация R-ZED-1 завершена (`done`): расширение, грамматика, LSP-прокси, задачи, отладка GDB (3334 и 3335/TCP) и исправления по ревью PR #29 проверены.

## Work Completed

- `specs/2026-12-06-zed-luch-extension.md` актуализирован: описаны профили 3334 и 3335/TCP, `zed_extension_api` 0.7.0 и changelog.
- Грамматика `zed-luch/tree-sitter-luch/`: generate проходит, corpus 7/7; выровнены приоритеты операторов, `;` после `if`, `float` с экспонентой и qualified `struct_literal`.
- Запросы `zed-luch/languages/luch/`: исправлены отступы `switch`, порядок `(identifier) @variable` перед `@attribute`, пути в `highlights.scm` и UTF-8 без BOM в `config.toml`.
- `extension.toml`, `Cargo.toml` (`0.7.0`), `src/lib.rs`; Rust WASM и UI проверены в Zed.
- `zed-luch/server/{jsonrpc.js,proxy.js}`: добавлена проверка `maxBufferSize` при разборе `Content-Length` и поддержка incremental `didChange`; `node zed-luch/server/test/definition.test.js` (2/2) зелёный.
- `.zed/tasks.json`, `.zed/debug.json`, `zed-luch/scripts/*.sh`, `compiler/tools/luch_zed.py`, `FirmwareBuilder.kt`, `zed-luch/README.md`, `compiler/README.md`.
- Task-файлы переведены в `done` и согласованы со спецификацией.

## Final Verification (2026-12-23)

- `tree-sitter test` (7/7), `cargo check`, `node .../definition.test.js` (2/2), `bash -n zed-luch/scripts/*.sh` — пройдены.
- Zed UI, Go to Definition (через сервер и fallback), сборка прошивки, QEMU (3334 и 3335/TCP), GDB attach и OpenOCD — проверены.
- `git status -- docs/ vscode-luch/ vscode-luch-debug/` пуст.
