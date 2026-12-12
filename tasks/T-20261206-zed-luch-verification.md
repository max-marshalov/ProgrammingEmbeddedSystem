# T-20261206-zed-luch-verification — Приёмка Zed-расширения Luch

- **Status:** backlog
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

1. [ ] Грамматика: `tree-sitter generate`, `tree-sitter test`; корпус покрывает
   весь синтаксис из `docs/language_spec.md` (целиком).
2. [ ] Zed smoke: dev extension, три примера, подсветка/скобки/отступы/outline;
   отдельно проверить строки и комментарии.
3. [ ] Задачи: IR для произвольного `.luch`, QEMU build/run для
   `examples/main.luch`; проверить `.bin`/`.elf` и `netduinoplus2`.
4. [ ] Отладка: QEMU `-S -gdb tcp:127.0.0.1:3333`, Zed GDB attach, breakpoint
   по строке, step/backtrace; повторить для TCP-target.
5. [ ] Гигиена: `git diff -- docs/` пуст; `.zed/build/` игнорируется;
   сгенерированные индексы не в коммите; README не обещает LSP.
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
