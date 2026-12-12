# Spec Analysis

## Explicit Requirements

- Tree-sitter-грамматика Luch, подсветка синтаксиса, скобки и отступы.
- `.zed/tasks.json`: компиляция текущего файла и запуск в QEMU.
- Задел под GDB, в том числе по TCP/IP.
- Проверить по `docs/requirements.md`, нужен ли базовый LSP.
- Соблюдать `AGENTS.md`, не менять `docs/`; сначала план, код позже.

## Inferred Requirements

- Расширение должно переживать Zed dev-extension установку без Rust-кода в MVP.
- Компиляция текущего файла в IR и QEMU-прошивку — разные сценарии: прошивка
  требует корневой `main.luch`.
- GDB DAP attach к QEMU должен использовать same-build `.elf`, а не `.bin`.
- TCP gdbstub по умолчанию слушать только `127.0.0.1`.

## Chosen Defaults

- Расширение: `editors/zed-luch/`; грамматика: `editors/zed-luch/tree-sitter-luch/`.
- Язык: `Luch`, суффикс `.luch`, line comments `// `, tab 4 пробела.
- Задачи: repo-local `.zed/tasks.json` + `editors/zed-luch/scripts/*.sh`.
- Отладка: `.zed/debug.json`, адаптер `GDB`, `request: attach`, `target`.
- LSP: не входит в MVP и в критерии приёмки.

## Acceptance Criteria

- Грамматика проходит `tree-sitter generate` и корпус `tree-sitter test`.
- Zed распознаёт `.luch`, подсвечивает, сопоставляет скобки, делает отступы и
  outline на примерах из `examples/`.
- Task компилирует текущий файл в `.ll`; QEMU-task собирает и запускает
  `main.luch` через `netduinoplus2`.
- GDB-attach по TCP останавливается на строке `.luch`, шагает и показывает стек.
- `docs/` не изменён; индексы перегенерированы скриптами.

## Out of Scope

- Изменения компилятора и языка, новые builtins/атрибуты.
- Полный LSP, автодополнение, диагностика в редакторе.
- Собственный DAP-адаптер и публикация расширения в маркетплейсе Zed.
- Проверка отладки на физической плате без доступа к стенду.
