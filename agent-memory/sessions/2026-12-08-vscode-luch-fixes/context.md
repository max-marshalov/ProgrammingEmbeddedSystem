# Контекст

- Цель: починить базовый цикл проверки расширения `vscode-luch/` по пяти
  рискам аудита `2026-11-25-vscode-luch-onboarding`.
- Ветка: `feature/vscode-extension`; рабочая копия
  `~/Проекты/ProgrammingEmbeddedSystem`, клон через `gh` (аккаунт GossHEAD).
- Окружение: Fedora 45, Node v26.14.0 через nvm (`~/.nvm`, в каждой новой
  shell — `. "$NVM_DIR/nvm.sh"`), OpenJDK 25, VS Code — Flatpak
  (`com.visualstudio.code`).
- Заведено: `tasks/T-20261208-vscode-luch-fixes.md`,
  `specs/2026-12-08-vscode-luch-behavior.md` (R-VSCODE-1).
- Ограничения: `docs/` не править; push/PR — только по запросу пользователя;
  `compiler/mvnw` в репозитории без бита исполнения — запуск через `sh`.
- Связи: [[2026-11-25-vscode-luch-onboarding]], `vscode-luch/`,
  [R-VSCODE-1](../../specs/2026-12-08-vscode-luch-behavior.md).
