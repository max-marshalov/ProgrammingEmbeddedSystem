# T-20261206-zed-luch-verification — Приёмка Zed-расширения Luch

- **Status:** backlog (ожидает Zed/QEMU/GDB/LLVM)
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
2. [ ] Zed smoke: dev extension, три примера, подсветка/скобки/отступы/outline;
   отдельно проверить строки и комментарии. Нет Zed/cargo.
3. [ ] Задачи: IR для произвольного `.luch`, QEMU build/start/stop для
   debugger fixture; проверить `.bin`/`.elf` и `netduinoplus2`. Нет JAR/LLVM/QEMU.
4. [ ] Отладка: `luch_debug.py --serve 3334`, Zed GDB attach, breakpoint по
   строке, step/backtrace; повторить для OpenOCD `127.0.0.1:3333`. Нет
   QEMU/GDB/OpenOCD.
5. [ ] Гигиена: `git diff -- docs/` пуст; `.zed/build/` игнорируется;
   сгенерированные индексы не в коммите; README не обещает лишнего.
6. [ ] Записать результат, перевести задачи в `done`; при расхождении обновить
   R-ZED-1 до закрытия.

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

## Final available checks (2026-12-15)

- Пройдены: `tree-sitter test` (5/5), `tree-sitter parse` (92/93, ожидаемый
  FAIL), четыре query и `node .../definition.test.js` (2/2).
- Не пройдены из-за отсутствия окружения: Zed dev-install/UI, IR/QEMU задачи,
  GDB attach. Это внешние блокеры, не падение созданных файлов.
- `git status -- docs/ vscode-luch/ vscode-luch-debug/` пуст.
