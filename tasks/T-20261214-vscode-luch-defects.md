# T-20261214-vscode-luch-defects — исправление дефектов vscode-luch

Status: done (локальная задача; ветка `fix/vscode-luch-defects` от `main`).
Spec: [2026-12-08-vscode-luch-behavior](../specs/2026-12-08-vscode-luch-behavior.md).

Why: живая проверка `luch-lang.vscode-luch@0.1.3` в изолированном VS Code
(2026-12-14) подтвердила три дефекта базового расширения. Два из них нарушают
основной цикл «открыть файл → Problems»: выключение `luch.diagnosticEnabled` не
убирает уже опубликованные диагностики, а отсутствие `java` даёт молчаливо
пустые диагностики. Третий — двойное расширение выходного файла в диалоге
сохранения (`main.ll.ll`, `main.bin.bin`). Тестирование `vscode-luch-debug`
отложено пользователем и в эту задачу не входит.

## Scope

Входит:

- `vscode-luch/client/server.js` — управление диагностиками при смене
  `diagnosticEnabled`, отчёт об ошибке запуска `java`.
- `vscode-luch/client/extension.js` — диалог сохранения `buildIR`/`buildFirmware`
  (если двойное расширение вызвано кодом расширения).
- `vscode-luch/test/lsp_server.test.js` (и при необходимости новые тестовые
  файлы) — безголовые LSP-регрессии.
- `vscode-luch/CHANGELOG.md`, `vscode-luch/README.md`,
  `specs/2026-12-08-vscode-luch-behavior.md` — поведение и changelog.
- `specs/INDEX.md` — только локальная регенерация, не коммитится.

Не входит:

- наблюдения из отчёта, не являющиеся дефектами: контекстный completion,
  hover по пользовательским символам, дерево document symbols, folding
  комментариев, обратная связь о результате сборки в терминале, поддержка
  Restricted Mode (`capabilities.untrustedWorkspaces`);
- `vscode-luch-debug` и его живое тестирование;
- изменения `compiler/` и `docs/`.

## Дефекты и исправления

### D1. `luch.diagnosticEnabled=false` не очищает опубликованные диагностики

Причина: `onDidChangeConfiguration` в `client/server.js` только обновляет
`config`; уже отправленные `textDocument/publishDiagnostics` остаются в
Problems до следующей правки/проверки документа. В `validateDocument` флаг
проверяется только до запуска компилятора, поэтому уже идущая проверка может
опубликовать результат после выключения.

Исправление:

- [x] При смене `diagnosticEnabled` на `false`: отменить debounce-таймеры,
      остановить активные процессы проверки открытых `.luch` документов и
      немедленно отправить `diagnostics: []` для каждого открытого `.luch`
      документа; результат уже начатой проверки не публиковать (проверка флага
      после `await` вместе с `validationSeq`).
- [x] При включении `diagnosticEnabled` заново перепроверить открытые `.luch`
      документы, чтобы диагностики вернулись без ручной правки.
- [x] Зафиксировать контракт в R-VSCODE-1 (раздел «Диагностики»).

### D2. Отсутствие `java` даёт молчаливые пустые диагностики

Причина: в `runLuchCheck` событие `error` процесса `spawn('java', ...)`
направляется в тот же `finish`, что и `close`, с пустым `stderr`; результат
превращается в `[]` без сообщения пользователю. Предупреждение при старте
проверяет Java только один раз и не связано с результатом проверки.

Исправление:

- [x] Развести `error` запуска `java` и обычное завершение компилятора:
      `finish` выполняется один раз, временные файлы удаляются.
- [x] При ошибке запуска один раз за сессию показать пользователю явную
      ошибку через LSP (`window/showMessage`/`showErrorMessage`) с текстом
      причины и продублировать в Output channel `Luch`; повторные попытки
      проверки не спамят сообщениями.
- [x] Зафиксировать контракт в R-VSCODE-1.

### D3. Двойное расширение файла в диалоге сохранения

Причина установлена: это ограничение платформы (Electron 42 / нативный
GTK-портал), а не логика расширения. Прямой вызов
`dialog.showSaveDialog({defaultPath: '/tmp/vsc/ws/probe.ll', filters: [{name: 'LLVM IR', extensions: ['ll']}]})`
вне VS Code возвращает `/tmp/vsc/ws/probe.ll.ll`; без `filters` —
`/tmp/vsc/ws/probe.ll`. В изолированном VS Code `showSaveDialog` с теми же
опциями возвращает `probe.ll.ll` и для `defaultUri` без расширения; если
ввести в поле имени `typed` (без расширения), возвращается `typed.ll`, а
`typed.ll` — `typed.ll.ll`. Расширение передаёт документированные
`defaultUri`/`filters` и не обходит ограничение переименованием пути.

Исправление:

- [x] Воспроизвести минимально в изолированном профиле VS Code (тот же способ,
      что в проверке: отдельные `--user-data-dir` и `--extensions-dir`):
      native/portal save dialog vs код `showSaveDialog` (`defaultUri`, фильтры).
- [x] Если причина в расширении — исправить `runBuildCommand` так, чтобы диалог
      возвращал имя с одним `.ll`/`.bin`; если причина внешняя (портал/VS Code) —
      зафиксировать ограничение в R-VSCODE-1 и README с воспроизведением, без
      обходного хака, меняющего пользовательский путь.
- [x] Зафиксировать результат расследования в spec changelog.

## Тесты и проверка

- [x] `vscode-luch/test/lsp_server.test.js`: после `didOpen` невалидного файла
      выставить `diagnosticEnabled: false` (через
      `workspace/didChangeConfiguration`) → приходит `publishDiagnostics` с
      пустым массивом без правки документа; результат незавершённой проверки не
      публикуется.
- [x] `vscode-luch/test/lsp_server.test.js`: повторное включение
      `diagnosticEnabled` возвращает диагностики без правки документа.
- [x] `vscode-luch/test/lsp_server.test.js`: сервер, форкнутый с `PATH` без
      `java`, на невалидном документе присылает ошибку пользователю один раз за
      сессию (проверка сообщения), повторная проверка не шлёт второе сообщение.
- [x] Живая проверка D1/D2/D3 в изолированном профиле VS Code (как в
      проверке 2026-12-14), с логами/скриншотами в отчёте.
- [x] `cd vscode-luch && npm test` зелёный.
- [x] `cd vscode-luch && npx @vscode/vsce package` собирает `.vsix`.
- [x] `python3 agents-workflow/maintenance/scripts/task_index.py` и
      `python3 agents-workflow/skills/spec-workflow/scripts/spec_index.py` (из
      корня; `specs/INDEX.md`, `tasks/INDEX.md` не коммитятся).

## DoD

- Выключение `luch.diagnosticEnabled` немедленно убирает все диагностики
  открытых `.luch` файлов; включение возвращает их без правки.
- Отсутствие `java` не выглядит как «файл чист»: пользователь один раз за
  сессию получает явную ошибку запуска.
- Диалог сохранения `.ll`/`.bin` в изолированном VS Code больше не добавляет
  второе расширение, либо ограничение воспроизведено и задокументировано.
- `npm test` и сборка `.vsix` зелёные; изменения отражены в R-VSCODE-1,
  `vscode-luch/CHANGELOG.md` и `vscode-luch/README.md`.

## Проверка (2026-12-14)

- `npm test` в `vscode-luch/`: 10 parser + 8 grammar + 16 LSP + 2 integration,
  Failed: 0. `npx @vscode/vsce package -o /tmp/vsc/vscode-luch-new2.vsix`:
  408 files, 640.41 KB.
- D1 live (`/tmp/vsc/live-d1.log`): `bad.luch` с `SYNTAX_ERROR`; после
  `diagnosticEnabled=false` диагностики `[]`; после `true` — `SYNTAX_ERROR`
  вернулся без правки файла.
- D2 live (`PATH` без `java`, `/tmp/vsc/live-d2.log`, скриншоты
  `/tmp/vsc/d2-output1.png` и `/tmp/vsc/d2-output2.png`): диагностики `[]`;
  Output channel `Luch` содержит
  `[Error - 6:44:22 PM] Не удалось запустить java для компилятора Luch: spawn java ENOENT`;
  после второй проверки содержимое панели не изменилось (pixel diff 0).
- D3 live: `showSaveDialog` с `defaultUri` `probe.ll` и фильтром `['ll']`
  вернул `probe.ll.ll`; без фильтра — `probe.ll`; ввод имени `typed` без
  расширения дал `typed.ll`. Прямой вызов Electron
  `dialog.showSaveDialog` воспроизвёл `probe.ll.ll` без VS Code и расширения.
  Ограничение описано в R-VSCODE-1, `vscode-luch/README.md` и CHANGELOG.
