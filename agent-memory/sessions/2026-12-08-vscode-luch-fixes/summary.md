# Итог

- Выполнена T-20261208-vscode-luch-fixes (R-VSCODE-1): все пять рисков аудита
  `2026-11-25-vscode-luch-onboarding` исправлены в `vscode-luch/` на ветке
  `feature/vscode-extension`.
- P0: временный файл проверки создаётся в каталоге исходника с fallback на
  `os.tmpdir()` (`client/server.js`); диагностики несут `severity: 1` (LSP
  Error) (`client/diagnostics.js`).
- P1: диалог прошивки больше не предлагает `.elf` (компилятор сам пишет
  sibling-elf); поиск JAR на клиенте и сервере проверяет sibling `../compiler`;
  грамматика подсвечивает строковые литералы (экранирование по
  `docs/language_spec.md` §1.3, незакрытый литерал — invalid) и тип `str`.
- Проверка: unit 9/9, интеграция с JAR 2/2, `vsce package` собирает `.vsix`.
  Вживую подтверждено: проект с `import` компилируется из temp-файла рядом с
  оригиналом (из `/tmp` — `MISSING_MODULE`); ошибки импортированных файлов
  ссылаются на реальные пути проекта.
- Окружение для повторной сборки: Node LTS через nvm (`~/.nvm`), Temurin
  JDK 17 в `~/.local/jdks` (`JAVA_HOME=<путь> sh compiler/mvnw package`);
  системный `java` — JRE без `javac`, им Maven не собрать.
- Состояние на конец работы: пять файлов `vscode-luch/`, новые `tasks/`,
  `specs/`, `agent-memory/` и `vscode-luch/package-lock.json` закоммичены
  и запушены в `feature/vscode-extension`; PR #21 обновлён.
