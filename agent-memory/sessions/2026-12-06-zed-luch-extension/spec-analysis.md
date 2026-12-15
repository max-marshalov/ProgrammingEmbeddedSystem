# Spec Analysis

## Explicit Requirements

- Tree-sitter-грамматика Luch, подсветка, скобки, отступы, outline.
- LSP с Go to Definition без изменения `vscode-luch`.
- `.zed/tasks.json`: IR, QEMU build/start/stop, OpenOCD, F4 build.
- GDB DAP attach по TCP к QEMU и OpenOCD, same-build `.elf`.
- `docs/` не менять; локальные индексы генерировать скриптами.

## Inferred Requirements

- QEMU-профиль требует корневой `main.luch`; IR-задача работает с любым.
- GDB stub только loopback; `.bin` не содержит DWARF.
- Zed dev extension должен собираться WASM и запускать Node-прокси.
- Локальная грамматика через `file://` требует git-репозиторий и `rev`.

## Chosen Defaults

- Расширение: `zed-luch/`; grammar `zed-luch/tree-sitter-luch/`.
- Язык `Luch`, суффикс `.luch`, line comments `// `, tab 4.
- LSP-сервер `zed-luch/server/proxy.js`, Node `--stdio`.
- QEMU `127.0.0.1:3334`; OpenOCD `127.0.0.1:3333`.
- Zed 1.32.0; `zed_extension_api` git-тег `v1.32.0`.

## Acceptance Criteria

- `tree-sitter generate`/`test` зелёные; реальные `.luch` разбираются, кроме
  намеренно невалидного.
- Zed распознаёт `.luch`, подсветка/скобки/отступы/outline работают.
- Go to Definition работает через прокси; VS Code-сервер не изменён.
- Задачи собирают IR/прошивку и управляют QEMU/OpenOCD.
- GDB attach останавливается на строке `.luch`, шагает, показывает стек.
- `docs/` не изменён; индексы перегенерированы.

## Out of Scope

- Собственный DAP-адаптер, публикация расширения.
- Изменение компилятора, языка и `vscode-luch`.
- Проверка физической платы без стенда.
