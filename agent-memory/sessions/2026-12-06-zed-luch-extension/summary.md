# Summary

## Status

План на согласовании; код и `.zed/*.json` ещё не создавались.

## Work Completed

- Изучены `AGENTS.md`, `docs/requirements.md`, `docs/language_spec.md`,
  `compiler/README.md`, `TASKS.md`.
- Проверены официальные документы Zed: language extensions, tasks, debugger,
  debugger extensions; GDB DAP (attach/target) и QEMU gdbstub.
- Создана сессия памяти, спецификация R-ZED-1 и пять задач с зависимостями.

## Current State

- `specs/2026-12-06-zed-luch-extension.md` — структура расширения, решения,
  риски, проверки, критерии приёмки.
- `tasks/T-20261206-zed-luch-*.md` — grammar, extension, tasks, debug,
  verification; все в `backlog`, ждут «согласовано».
- LSP признан необязательным: требования требуют DWARF/отладчик и формат
  диагностики CLI, но не language server.

## Remaining Follow-Ups

- После согласования: реализовать грамматику и запросы, затем упаковку
  расширения, затем `.zed/tasks.json` и `.zed/debug.json`.
- Перегенерировать локальные индексы после изменения задач/спеки.
