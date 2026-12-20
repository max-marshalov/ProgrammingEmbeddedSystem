# T-20261206-zed-luch-debug — Задел отладки GDB/DAP, включая TCP

- **Status:** in-progress
- **Spec:** R-ZED-1
- **Pending verification:** повторная проверка Zed, ARM GDB DAP и QEMU после ревью
- **Model:** opencode/deepseek-v4.1-flash-free

## Goal

Подключить встроенный GDB DAP Zed к QEMU gdbstub по TCP и зафиксировать тот же
контракт для OpenOCD/удалённого gdbstub, используя same-build `.elf` с DWARF.

## Scope

- `.zed/debug.json`.
- `editors/zed-luch/scripts/luch-qemu-debug.sh`, `luch-qemu-stop.sh` (общие с
  task-задачей, если возможно).
- `editors/zed-luch/README.md` — раздел отладки.

## Plan

1. [ ] Проверить в текущей версии Zed/GDB (≥14.1) адаптер `GDB`, `request:
   attach`, поле `target` и поведение `program` для remote target.
2. [ ] Добавить debug-конфигурацию «Luch: debug QEMU (TCP)»: `adapter = "GDB"`,
   `request = "attach"`, `target = "127.0.0.1:3333"`, `program =
   "$ZED_WORKTREE_ROOT/.zed/build/firmware.elf"`, `build` = QEMU build task.
3. [ ] Добавить скрипт запуска QEMU с `-S -gdb tcp:127.0.0.1:3333`, PID-файлом
   и `trap`-очисткой; отдельный stop-task завершает QEMU по PID.
4. [ ] Добавить конфигурацию для платы/OpenOCD: тот же GDB attach, `target` из
   `LUCH_GDB_TARGET` (по умолчанию `127.0.0.1:3333`); описать запуск
   `openocd` и использование `.elf`.
5. [ ] Добавить конфигурацию «Luch: debug remote gdbserver (TCP)» с
   документированным `host:port`; предупредить, что gdbstub не имеет
   аутентификации и по умолчанию должен слушать loopback.
6. [ ] Проверить: breakpoint по строке `.luch`, stop, step/next, backtrace,
   просмотр переменных в QEMU; повторить attach к TCP-target.

## Acceptance

- `.zed/debug.json` содержит рабочие GDB attach-конфигурации для QEMU и
  удалённого gdbstub.
- Для QEMU breakpoint по строке `main.luch` срабатывает; step/next и backtrace
  работают; используется `.elf`, не `.bin`.
- QEMU-процесс корректно завершается stop-задачей; PID-файл не остаётся.
- README фиксирует GDB ≥14.1, remote `target`, ограничения DWARF/Luch и
  требование loopback.

## Non-goals

- Собственный DAP-адаптер.
- Проверка на физической плате без стенда.
- Поддержка `str`/полного DWARF-выражений Luch сверх того, что даёт GDB.
- LSP.

## Реализация и проверка

Два сценария в `.zed/tasks.json` запускают сборку с `-g` и QEMU через
`compiler/tools/luch_zed.py`. После сообщения о готовности профиль
`Luch: attach to QEMU (TCP)` подключает GDB к `127.0.0.1:3333`.
Процесс QEMU завершается через Ctrl+C в терминале задачи. Поддержка
удалённого адреса описана в `.zed/README.md`.

Прошли проверки публикации ELF после запуска сервера и сохранения ELF
при занятом порте. На Windows подтверждены сборка прошивки, подключение
Zed через GDB и TCP, остановка в `calc.luch`, шаг и просмотр `result`.

По ревью добавлены таймаут сборки, выбор GDB через PATH, `python3`,
относительные пути DWARF по `LUCH_DEBUG_ROOT` и отладочные проверки
по маркерам исходников.
