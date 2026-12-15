# Reasoning

## Main Decisions

- **LSP-прокси.** Нужен Go to Definition без изменения `vscode-luch`; прокси
  пересылает сообщения и обрабатывает только `initialize`/definition.
- **Fallback initialize.** Если Node-сервер не стартует, прокси отвечает сам,
  чтобы навигация оставалась доступной; LSP-функции без сервера дают пустой
  результат.
- **GDB DAP.** Встроенный адаптер Zed принимает `target` для remote attach;
  `.zed/debug.json` использует `DebugScenario`, поэтому схема `pid` не мешает.
- **QEMU stop.** `luch_debug.py` управляет QEMU; отдельный PID-файл не нужен,
  stop-задача завершает процессы по командной строке.
- **Локальная грамматика.** `file://` требует git-репозиторий; выбран
  родительский checkout, поэтому grammar должна быть в `HEAD`.

## Tradeoffs

- Абсолютный `file://` удобен здесь, но требует правки при другом checkout;
  README это фиксирует.
- `HEAD` даёт свежую грамматику, но dev install ломается до коммита.
- `pkill` проще PID-файла, но зависит от шаблона командной строки.

## Risks

- `cargo`/Zed API не проверены; возможны ошибки WASM-сборки.
- GDB DAP + `.zed/debug.json` не проверены на реальном QEMU/OpenOCD.
- `query`-запросы проверены синтаксически, не визуально в Zed.
- `docs/language_spec.md` нестабилен; `float`/`cfg` разобраны как compat.

## Notes For Future Agent Runs

- Не считать `.bin` носителем DWARF: использовать same-build `.elf`.
- Перед dev install закоммитить `zed-luch/tree-sitter-luch`.
- Проверять stop-задачи: не убить чужие `qemu-system-arm`/`openocd`.
