# Итог

- Выполнена T-20261208-vscode-luch-test-coverage: LSP и грамматика vscode-luch
  получили тесты; сервер приведён к реальному API `vscode-languageserver@^9`.
- Найдено тестом: `createServer()` отсутствует в v9 — LSP-часть расширения
  падала при старте; порт на `createConnection(ProposedFeatures.all)` +
  `onDidChangeContent` (в v9 нет `onDidChange`). Ответ
  `workspace/configuration` приходит массивом — форма с `settings.luch`
  теряла конфигурацию при старте.
- Безголовый LSP-тест: `fork(server.js, ['--node-ipc'])`, JSON-RPC поверх
  канала IPC; клиент обязан отвечать на `workspace/configuration` и
  `workspace/workspaceFolders` (иначе validateDocument виснет — реальный
  languageclient отвечает сам).
- Итог прогона: 9 unit парсер + 6 грамматика + 8 LSP + 2 интеграция = 25,
  `.vsix` собирается.
- Открыто: workflow CI во `vscode-luch/.github/workflows/` — GitHub запускает
  только корневые workflows; перенос в корень (с фильтром `paths:`) ждёт
  решения владельца. package.json указывает `repository.url` на отдельный
  репозиторий `luch-lang/vscode-luch` — возможно, так и планировалось.
- Связи: [[2026-12-08-vscode-luch-fixes]], [R-VSCODE-1](../../specs/2026-12-08-vscode-luch-behavior.md).

## Ручная проверка (пользователь, Extension Development Host)

- Подтверждено: коллизия `vscode-luch.checkFile` («command already exists»,
  падение инициализации) исправлена удалением executeCommandProvider из
  capabilities сервера (0.1.2, коммит `3f99b75`).
- Java в песочнице Flatpak: `org.freedesktop.Sdk.Extension.openjdk17` +
  `flatpak override --user com.visualstudio.code --env=FLATPAK_ENABLE_SDK_EXT=openjdk17`,
  полный перезапуск VS Code.
- Итог: диагностика в Problems работает (SYNTAX_ERROR с позицией, severity
  Error), подсветка на месте, уведомлений об ошибках нет.

## Review round и CI

- Ревью sergoops (request changes) отработано: 4 коммита (CI в корень со
  сборкой JAR, seq-guard диагностик, грамматика 0xFF/3.14/void, normPath,
  экранирование, тесты hardened), merge `main` в ветку (конфликт TASKS.md
  разрешён), push — потребовался `workflow` scope у gh-токена
  (`gh auth refresh -s workflow`).
- Первый в истории репозитория прогон CI: run 48149052710, обе job
  (ubuntu-latest, windows-latest) зелёные; Windows-ветка подтвердила
  `pathToFileURL`. Предупреждение: setup-java v4 deprecated → v5.
- Открыто: `prompts/2026-11-25.md` (добавлен базовым коммитом коллеги,
  политика prompts/ — только по явной просьбе) — решение за коллегой.
