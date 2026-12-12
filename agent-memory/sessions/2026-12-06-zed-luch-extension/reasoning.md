# Reasoning

## Main Decisions

- **Tree-sitter-first.** Zed использует Tree-sitter для подсветки, скобок,
  отступов и outline; для базовой поддержки LSP не нужен.
- **LSP не требуется.** `docs/requirements.md` (целиком) требует DWARF,
  breakpoints, stepping и формат диагностики, но не language server. LSP —
  отдельное будущее улучшение.
- **GDB DAP attach.** GDB ≥14.1 поддерживает DAP; для удалённой цели в attach
  есть поле `target`, передаваемое в `target remote`. Это закрывает QEMU и
  OpenOCD без своего адаптера.
- **Repo-local tasks.** `.zed/tasks.json` в корне проекта даёт задачи разработчикам
  Luch; расширение остаётся грамматикой/языком. Публикация задач в чужие
  проекты не входит в MVP.

## Tradeoffs

- `CodeLLDB` тоже умеет remote, но `docs/toolchain.md` фиксирует GDB/OpenOCD;
  GDB DAP ближе к существующему стеку.
- Один общий wrapper-скрипт проще, чем дублировать команды в JSON, но требует
  shell; для Windows позже добавить `.ps1` или документированный WSL-путь.
- QEMU можно запускать `-kernel`, но текущий probe использует `-device loader`
  на двух адресах; используем проверенный способ.

## Risks

- Конфликты/неоднозначности грамматики (`ref [T]`, `T[N]`, `@builtin`, `#[attr]`,
  `switch` labels, диапазоны).
- Zed extension API и формат `extension.toml` меняются; проверять на текущей
  версии Zed.
- GDB DAP может требовать `program` даже для attach к remote target.
- QEMU-процесс после detach остаётся; нужен явный stop-task/PID-файл.
- Открытый gdbstub не имеет аутентификации; слушать только loopback.

## Notes For Future Agent Runs

- Не писать в `docs/`; цитировать документы целиком.
- Не считать `.bin` носителем DWARF: для GDB использовать `.elf` той же сборки.
- Проверить адаптер `GDB` в текущей версии Zed перед реализацией debug-задачи.
