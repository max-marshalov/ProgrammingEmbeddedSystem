# T-20261206-zed-luch-extension — Упаковка Zed-расширения Luch

- **Status:** backlog
- **Spec:** R-ZED-1
- **Blocked by:** T-20261206-zed-luch-grammar
- **Model:** opencode/deepseek-v4.1-flash-free

## Goal

Собрать минимальное dev-extension Zed, которое регистрирует язык `Luch`,
подключает Tree-sitter-грамматику и запросы, распознаёт `.luch` и не требует
Rust-кода в MVP.

## Scope

- `editors/zed-luch/extension.toml`.
- `editors/zed-luch/languages/luch/config.toml` и запросы из grammar-задачи.
- `editors/zed-luch/README.md` — установка, dev-extension, env-переменные.
- `Cargo.toml`/`src/lib.rs` только если без Rust-кода Zed не работает.

## Plan

1. [ ] Создать `extension.toml`: `id`, `name`, `version`, `schema_version`,
   `authors`, `description`, `repository`.
2. [ ] Зарегистрировать грамматику в `[grammars.luch]`; для локальной разработки
   использовать `file://` на `tree-sitter-luch`, для публикации оставить
   документированное место под отдельный git-репозиторий и `rev`.
3. [ ] Подключить `languages/luch/config.toml` и запросы; проверить, что Zed
   отображает язык как `Luch`, а `.luch` открывается с нужным языком.
4. [ ] Установить каталог как dev extension (`zed: install dev extension`),
   проверить `zed: open log`; при необходимости задать `WASI_SDK_PATH`.
5. [ ] Описать в `README.md`: установку, ограничения MVP (нет LSP), как
   обновлять грамматику, где лежат задачи и debug-конфигурации.
6. [ ] Проверить, что расширение не требует Rust, если Zed довольствуется
   Tree-sitter и `config.toml`; иначе добавить минимальный `Cargo.toml` и
   обосновать в отчёте.

## Acceptance

- `zed: install dev extension` на `editors/zed-luch` завершается успешно.
- `.luch` определяется как `Luch`; подсветка, скобки, отступы и outline
  работают на примерах.
- `extension.toml` валиден для текущей версии Zed; грамматика подключена.
- В README нет обещаний LSP и публикации, которых нет в MVP.

## Non-goals

- Публикация расширения в маркетплейсе.
- Language server, DAP-адаптер или Rust-код без необходимости.
- Изменение `docs/` и компилятора.
