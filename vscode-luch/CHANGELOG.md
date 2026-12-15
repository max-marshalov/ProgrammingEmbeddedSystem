# Changelog

## [Unreleased] — 2026-12-14

### Fixed
- `luch.diagnosticEnabled=false` теперь немедленно снимает опубликованные
  диагностики открытых `.luch` документов, отменяет отложенные проверки и не
  публикует результат уже идущей проверки; включение заново проверяет
  открытые документы без правки.
- Ошибка запуска `java` (например, отсутствует в `PATH`) один раз за сессию
  показывается пользователю как ошибка LSP и дублируется в Output channel
 `Luch`; повторные проверки сообщение не повторяют.

### Changed
- User-facing messages and setting descriptions translated to English.

### Known limitations
- На Linux (VS Code 1.138.0 / Electron 42) диалог сохранения с фильтром
  `.ll`/`.bin` дублирует расширение (`main.ll.ll`, `main.bin.bin`), если
  принять имя по умолчанию или ввести имя с расширением; ввод имени без
  расширения (`main`) даёт `main.ll`/`main.bin`. Ограничение воспроизводится
  вне расширения прямым вызовом Electron `dialog.showSaveDialog` с
  `filters`; см. R-VSCODE-1.

## [0.1.3] — 2026-12-08

### Fixed
- Гонка устаревших диагностик: результат перебитого запуска проверки
  (правка/сохранение/закрытие) больше не публикуется в Problems.
- Грамматика: многорядные литералы `0xFF`/`0b101`/`0o777`, `float`
  больше не разбивается на `dec(3)` + `.` + `dec(14)`, `void` отнесён к типам.
- `normPath` не понижает регистр на регистрозависимых файловых системах.
- Клиент: проверка Java при старте не блокирует extension host;
  аргументы сборки экранируются для shell (кавычки, `$`, бэктики).
- Сервер: `stdout` компилятора вычитывается, `stderr` ограничен, ошибки
  fallback-записи временного файла не дают unhandled rejection.

### Changed
- Workflow CI перенесён в корень репозитория (`.github/workflows/
  vscode-luch-ci.yml`) и собирает JAR компилятора перед тестами.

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
