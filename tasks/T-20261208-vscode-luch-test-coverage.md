# T-20261208-vscode-luch-test-coverage: Тесты LSP и грамматики vscode-luch

Status: done. Spec: [2026-12-08-vscode-luch-behavior](../specs/2026-12-08-vscode-luch-behavior.md).
Why: инкремент из reasoning сессии `2026-11-25-vscode-luch-onboarding`: после
стабилизации базового цикла — тесты LSP/грамматики, и лишь затем новые
IDE-функции. Сейчас покрыты только парсер диагностик и связка с JAR; поведение
сервера (диагностики открытого документа, резолв импортов) и грамматика тестов
не имеют.

## Scope

Входит:

- `vscode-luch/test/lsp_server.test.js` — безголовый LSP-тест: сервер
  форкается с `--node-ipc`, протокол гоняется напрямую через канал IPC;
  сценарии: handshake + конфигурация, валидный документ, синтаксическая
  ошибка, проект с импортом (несохранённый main.luch + реальный импорт).
- `vscode-luch/test/grammar.test.js` — проверка грамматики без новых
  зависимостей: структура репозиториев и поведение regex-правил строк.
- `vscode-luch/client/server.js` — тип `str` в completion/hover (согласовано
  с грамматикой и спецификацией языка).
- `vscode-luch/package.json` — скрипты тестов; `vscode-luch/.github/workflows/ci.yml`
  — единая точка запуска через `npm test`.
- `specs/2026-12-08-vscode-luch-behavior.md`, `TASKS.md`, `agent-memory/`.

Не входит:

- перенос CI в корень репозитория (требует решения владельца: сигнал —
  `repository.url` в package.json указывает на отдельный репозиторий
  `luch-lang/vscode-luch`);
- новые IDE-функции — следующая задача;
- `docs/`; push — по установленному порядку с согласия пользователя.

## План

- [ ] LSP-тест: fork `--node-ipc`, initialize/initialized, ответ на
      `workspace/configuration`, didOpen → publishDiagnostics.
- [ ] Сценарий импорта: tmp-проект с `shared.luch`, несохранённый main.luch
      без ошибок; затем битый импорт — ожидается диагностика с реальным
      путём проекта.
- [ ] SKIP без JAR, как у `run_tests.js`.
- [ ] Грамматика: `#strings` в patterns, `str` в types, regex-правила
      экранирования/незакрытой строки.
- [ ] `str` в types/hover сервера.
- [ ] `npm test` запускает всё; CI-манифест вызывает `npm test`.
- [ ] Спека/changelog, прогон, коммит.

## DoD

- `npm test` зелёный: 9 unit парсер + 2 интеграция + LSP-сценарии + грамматика.
- LSP-тест падает, если диагностика теряет severity/paths или импорты снова
  резолвятся от `/tmp`.
- `.vsix` собирается.
