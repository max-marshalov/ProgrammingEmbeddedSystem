# T-20261206-zed-luch-extension — Упаковка Zed-расширения Luch

- **Status:** done
- **Spec:** R-ZED-1
- **Blocked by:** none
- **Model:** opencode/deepseek-v4.1-flash-free

## Goal

Собрать dev-extension Zed, которое регистрирует язык `Luch`, подключает
Tree-sitter-грамматику и запросы, распознаёт `.luch` и запускает LSP-прокси с Go
to Definition.

## Scope

- `zed-luch/extension.toml`, `zed-luch/Cargo.toml`, `zed-luch/src/lib.rs`.
- `zed-luch/languages/luch/config.toml` и запросы из grammar-задачи.
- `zed-luch/server/{jsonrpc.js,proxy.js}` и тесты.
- `zed-luch/README.md` — установка, dev-extension, env-переменные.

## Plan

1. [x] Создать `extension.toml`: `id`, `name`, `version`, `schema_version`,
   `authors`, `description`, `repository`.
2. [x] Зарегистрировать грамматику в `[grammars.luch]` с удалённым репозиторием
   проекта, `path = "zed-luch/tree-sitter-luch"` и закреплённым commit SHA
   грамматики.
3. [x] Подключить `languages/luch/config.toml` и запросы.
4. [x] Добавить минимальный Rust-код: `language_server_command` возвращает
   `node` и `<worktree>/zed-luch/server/proxy.js --stdio`.
5. [x] Установить каталог как dev extension и проверить `zed: open log`.
6. [x] Описать в `README.md`: установку, ограничения, обновление грамматики,
   задачи и debug-конфигурации.

## Current state (2026-12-24)

- `extension.toml`, `Cargo.toml`, `src/lib.rs` созданы.
- `Cargo.toml` использует `zed_extension_api` 0.7.0; `cargo check` проходит,
  README согласован с минимальной версией Zed 1.32.0.
- `extension.toml` использует удалённый репозиторий проекта и закреплённый
  commit SHA грамматики; Zed делает `git fetch` при установке.
- `src/lib.rs` не использует `PathBuf::is_file()` (возможный sandbox WASM);
  проверка файла оставлена самому Node.js.
- Dev-extension установлен и проверен в отдельном профиле Zed: язык `Luch`,
  подсветка, outline, скобки, автоотступы и Go to Definition.
- `node zed-luch/server/test/definition.test.js` проходит: fake LSP-сервер и
  Go to Definition в соседний файл, плюс fallback без сервера (2/2).
- `vscode-luch/client/server.js`, `extension.js` и `diagnostics.js` не изменены.

## Acceptance

- `zed: install dev extension` на `zed-luch/` завершается успешно.
- `.luch` определяется как `Luch`; подсветка, скобки, отступы и outline
  работают на примерах.
- `extension.toml` валиден для текущей версии Zed; грамматика подключена.
- LSP-прокси запускается, добавляет Go to Definition и не меняет
  `vscode-luch`.
- README не обещает публикацию, которой нет.

## Non-goals

- Публикация расширения в маркетплейсе.
- Собственный DAP-адаптер.
- Изменение `docs/`, компилятора и `vscode-luch`.

## Final available checks (2026-12-24)

- `node zed-luch/server/test/definition.test.js`: 2/2 (fake server и fallback
  без сервера).
- `node --check`: прокси и тесты без синтаксических ошибок.
- `tomllib`: `extension.toml`, `Cargo.toml`, `config.toml` валидны.
- `cargo check` в `zed-luch` проходит; dev-install и ручная проверка Zed UI
  выполнены.
