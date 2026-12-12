# Context

## Task

Спроектировать расширение Zed для языка Luch (`.luch`): Tree-sitter-грамматика,
подсветка, скобки, отступы, `.zed/tasks.json` для компиляции и QEMU, задел под
GDB/DAP (включая TCP). Код не писать до согласования плана.

## Repo Facts

- `docs/` — человеческий источник, агенту писать нельзя.
- `compiler/README.md`: CLI `luch <main.luch> --profile qemu --llvm-bin <dir> -o firmware.bin`
  создаёт `firmware.elf`; QEMU-профиль — STM32F405 `netduinoplus2`.
- `compiler/runtime/tests/qemu_probe.py` загружает образ через `-device loader`
  по адресам `0x00000000` и `0x20000000`.
- `docs/toolchain.md`: `gdb` 18.1, `openocd` 0.12, `qemu-system-arm` 11.1.
- Ветка `feat/zed-integration`, рабочее дерево чистое.

## Constraints

- Не менять `docs/`; не писать код до явного согласования.
- Ссылаться на нестабильные `docs/language_spec.md` и `docs/requirements.md`
  целиком, без номеров пунктов.
- Локальные индексы `tasks/INDEX.md`, `specs/INDEX.md`, `agent-memory/LATEST.md`
  генерируются скриптами и не редактируются вручную.

## Active Decisions

- MVP без LSP: Zed Tree-sitter достаточно для подсветки, скобок, отступов,
  outline; `docs/requirements.md` LSP не требует.
- Отладка — встроенный GDB DAP Zed: `request: attach`, `target` для TCP
  (`127.0.0.1:3333`), `program` — same-build `.elf`.
- Задачи — repo-local `.zed/tasks.json` + helper-скрипты; расширение не обязано
  внедрять задачи в чужие проекты.
- Публикация грамматики потребует отдельного git-репозитория; локально
  использовать `file://` в `extension.toml`.

## Relevant Paths

- `specs/2026-12-06-zed-luch-extension.md` — Spec: R-ZED-1.
- `tasks/T-20261206-zed-luch-grammar.md` и соседние задачи.
- `docs/language_spec.md`, `docs/requirements.md`, `docs/toolchain.md`,
  `compiler/README.md`.
- `agent-memory/sessions/2026-10-29-gdb-integration/` — [[gdb-integration]].
