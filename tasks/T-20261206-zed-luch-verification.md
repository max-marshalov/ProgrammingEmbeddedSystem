# T-20261206-zed-luch-verification — Приёмка Zed-расширения Luch

- **Status:** done
- **Spec:** R-ZED-1
- **Blocked by:** T-20261206-zed-luch-grammar,
  T-20261206-zed-luch-extension, T-20261206-zed-luch-tasks,
  T-20261206-zed-luch-debug
- **Model:** opencode/deepseek-v4.1-flash-free

## Goal

Проверить расширение по критериям R-ZED-1, зафиксировать воспроизводимые
команды и убедиться, что `docs/` и компилятор не затронуты.

## Scope

- Отчёт проверки в `research/` или в этой задаче (без изменения `docs/`).
- Обновление локальных индексов `tasks/`, `specs/`, `agent-memory/`.
- Согласование README расширения с фактическим поведением.

## Plan

1. [x] Грамматика: `tree-sitter generate`, `tree-sitter test`; корпус покрывает
   ключевой синтаксис из `docs/language_spec.md` (целиком) и примеры.
2. [x] Zed smoke: dev extension, подсветка/скобки/отступы/outline, Go to Definition (с LSP-сервером и в fallback-режиме).
3. [x] Задачи: IR для текущего `.luch` (`.zed/build/<file>.ll`), QEMU build/start (3334 и 3335/TCP), OpenOCD и F4 Discovery.
4. [x] Отладка: `luch_debug.py --serve 3334` и `luch_zed.py` на `3335` (`.zed/build/tcp/firmware.elf`), Zed GDB attach, breakpoint по строке, step и просмотр переменных.
5. [x] Гигиена: `git diff -- docs/ vscode-luch/` пуст; `.zed/build/` игнорируется; README и спецификация согласованы.
6. [x] Записать результат, перевести задачи в `done` и синхронизировать R-ZED-1.

## Acceptance

- Все критерии приёмки R-ZED-1 выполнены или явно отмечены как невозможные без
  стенда/окружения.
- Команды проверки воспроизводимы из корня репозитория.
- `docs/` не изменён; компилятор и язык не изменены.
- `tasks/INDEX.md`, `specs/INDEX.md`, `agent-memory/LATEST.md` перегенерированы.
- Итоговый отчёт содержит модель и дату.

## Non-goals

- Публикация расширения.
- Новые функции сверх R-ZED-1.
- Проверка физической платы без доступа к ней.

## Final available checks (2026-12-23)

- Пройдены: `tree-sitter test` (7/7), `cargo check`, Maven-тесты, `node .../definition.test.js` (2/2) и `test_luch*.py` (28 OK).
- Проверены в Zed UI: подсветка, скобки, отступы, outline, Go to Definition (через сервер и fallback), задачи IR/QEMU (3334 и 3335/TCP), GDB attach и запуск OpenOCD.
- Исправлены замечания ревью PR #29; `docs/` и `vscode-luch/` не изменены.
