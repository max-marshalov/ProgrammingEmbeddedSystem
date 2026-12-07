# Changelog

## [0.1.2] — 2026-12-08

### Fixed
- Активация расширения: убран `executeCommandProvider` из capabilities LSP —
  клиент `vscode-languageclient` сам регистрирует эти команды, ручная
  регистрация `vscode-luch.checkFile` на клиенте приводила к коллизии
  «command already exists» и падению инициализации сервера.

## [0.1.1] — 2026-12-08

### Fixed
- LSP-сервер запускается: порт на API `vscode-languageserver@^9`
  (`createConnection(ProposedFeatures.all)`, `onDidChangeContent`).
- Проверка несохранённого документа: временный файл создаётся в каталоге
  исходника, относительные `import` резолвятся; fallback на `os.tmpdir()`.
- Диагностики несут валидный severity Error (LSP 1) вместо 0.
- Диалог сборки прошивки предлагает только `.bin` (компилятор сам пишет
  sibling-`.elf`).
- Поиск JAR компилятора проверяет sibling `../compiler/target` на клиенте
  и на сервере.
- Ответ `workspace/configuration` разбирается как массив протокола.
- Подсветка строковых литералов (экранирование по спецификации языка,
  незакрытый литерал — ошибка) и типа `str`; `str` в completion/hover.

### Added
- `test/lsp_server.test.js`: безголовый LSP-тест (fork `--node-ipc`) —
  handshake, валидный документ, импорт несохранённого документа, битый
  импорт с реальным путём, SYNTAX_ERROR.
- `test/grammar.test.js`: проверка грамматики без зависимостей.
- `npm test` запускает всё; скрипты `test:unit`, `test:lsp`, `test:integration`.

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
