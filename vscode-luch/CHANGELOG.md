# Changelog

## [0.1.0] — 2025-11-25

### Added
- Подсветка синтаксиса (.tmLanguage).
- Конфигурация языка: комментарии, скобки, автозакрытие и отступы.
- LSP-диагностика: debounce 800 мс, `file://` URI и очистка при `didClose`.
- Команды Build LLVM IR, Build Firmware, Check Current File и Show Output Log.
- OutputChannel Luch.
- Проверка Java при старте.
- Одно предупреждение за сессию при отсутствии JAR.
- Таймаут 30 с и отмена предыдущего процесса.
- IntelliSense: completion (keywords, types, @-builtins, `@[isr(...)]`), hover (типы и builtins), document symbols (`fn`/`struct`/`enum`/`static`/`const`) и folding `{ … }`.
- Тесты: `run_tests.js` и `parse_diagnostics.test.js`.
- CI: GitHub Actions.
- LICENSE, `.vscodeignore`, `.vscode/launch.json`.

### Known limitations
- Нет `formattingProvider`.
- Нет `definitionProvider` и `referencesProvider`.
