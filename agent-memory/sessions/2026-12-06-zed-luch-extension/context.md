# Context

## Task

Довести расширение Zed для Luch: Tree-sitter, запросы, LSP-прокси с Go to
Definition, задачи QEMU/IR и GDB DAP attach.

## Repo Facts

- `docs/` — human-only; не редактируется агентом.
- Ветка `feat/zed-integration`; расширение в корне `zed-luch/`.
- Zed 1.32.0/API 0.8.0; `zed_extension_api` берётся из git-тега `v1.32.0`.
- `zed-luch/extension.toml` ссылается на родительский git-repo через
  `file:///home/romay/Kluchev/ProgrammingEmbeddedSystem`, `rev = "HEAD"`,
  `path = "zed-luch/tree-sitter-luch"`.
- QEMU-порт 3334 (`luch_debug.py --serve`), OpenOCD 3333; только loopback.
- `compiler/tools/luch_debug.py --serve` сам запускает QEMU; PID-файла нет.

## Constraints

- Не менять `docs/`, `vscode-luch/client/server.js`, компилятор и язык.
- Не редактировать генерируемые `tasks/INDEX.md`, `specs/INDEX.md`,
  `agent-memory/LATEST.md` вручную.
- Внешнее окружение без `cargo`, `zed`, JAR, LLVM 23.1, QEMU/GDB; проверять
  только доступное.

## Active Decisions

- Отдельный LSP-прокси, а не правка VS Code-сервера.
- Go to Definition реализован локально в прокси; остальные LSP-функции
  пересылаются.
- GDB DAP attach через `target`; `.zed/debug.json` — `DebugScenario`, `pid`
  не требуется.
- QEMU stop — по шаблону командной строки, без PID-файла.

## Relevant Paths

- Spec: R-ZED-1 `specs/2026-12-06-zed-luch-extension.md`.
- Задачи: `tasks/T-20261206-zed-luch-{grammar,extension,tasks,debug,verification}.md`.
- `zed-luch/`, `.zed/tasks.json`, `.zed/debug.json`.
- `docs/language_spec.md`, `compiler/README.md`, `compiler/tools/luch_debug.py`.
