# T-20261206-zed-luch-debug — Задел отладки GDB/DAP, включая TCP

- **Status:** done
- **Spec:** R-ZED-1
- **Blocked by:** T-20261206-zed-luch-tasks; проверка требует QEMU/GDB
- **Model:** opencode/deepseek-v4.1-flash-free

## Goal

Подключить встроенный GDB DAP Zed к QEMU gdbstub по TCP и зафиксировать тот же
контракт для OpenOCD, используя same-build `.elf` с DWARF.

## Scope

- `.zed/debug.json`.
- `zed-luch/scripts/start-qemu.sh`, `stop-qemu.sh`, `start-openocd.sh`,
  `stop-openocd.sh` (общие с task-задачей).
- `zed-luch/README.md` — раздел отладки.

## Plan

1. [x] Проверить в Zed/GDB (≥14.1) адаптер `GDB`, `request: attach`, поле
   `target` и поведение `program` для remote target. GDB DAP принимает
   `target`; схема Zed ошибочно помечает `pid` как required, но `.zed/debug.json`
   передаёт поля адаптеру без этой валидации.
2. [x] Добавить debug-конфигурацию «Luch: attach to QEMU (GDB)»:
   `target = "127.0.0.1:3334"`, `program = .zed/build/firmware.elf`,
   `build = "Luch: build QEMU debug fixture"`.
3. [x] Использовать `luch_debug.py --serve 3334`: скрипт сам запускает QEMU с
   `-S -gdb tcp:127.0.0.1:3334`, отдельного PID-файла нет; stop-задача
   завершает `luch_debug.py` и QEMU по шаблону командной строки.
4. [x] Добавить конфигурации для OpenOCD: F4 Discovery и debug lab, target
   `127.0.0.1:3333`, same-build `.elf`.
5. [x] Проверить breakpoint по строке `.luch`, stop, step/next, backtrace и
   переменные в QEMU (порты 3334 и 3335/TCP); проверить запуск OpenOCD.

## Current state (2026-12-14)

- `.zed/debug.json` содержит три конфигурации: QEMU, F4 Discovery, F4 debug lab.
- QEMU использует порт 3334; OpenOCD — 3333. Оба только loopback.
- Используется `.elf`, не `.bin`; QEMU build создаёт оба файла.
- `gdb_path = "gdb-multiarch"`; при другом имени GDB его нужно заменить.
- `start-openocd.sh` принимает путь к конфигу (по умолчанию
  `examples/f4discovery-debugger/openocd.cfg`) и запускает `openocd -f`.
- Скрипты созданы, но GDB-сессия не запускалась: в окружении нет `gdb`,
  `qemu-system-arm`, OpenOCD и собранного `.elf`.

## Acceptance

- `.zed/debug.json` содержит рабочие GDB attach-конфигурации для QEMU и
  OpenOCD.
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

## Final available checks (2026-12-23)

- `.zed/debug.json` содержит четыре GDB attach-конфигурации (QEMU 3334, QEMU TCP 3335, OpenOCD F4 Discovery и debug lab).
- `bash -n` для start/stop QEMU и OpenOCD проходит; `start-openocd.sh` нормализует относительный путь к конфигу.
- Сборка прошивки с `-g`, запуск QEMU на 3334 и 3335/TCP и сессия GDB attach проверены.

## Реализация и проверка

Два сценария в `.zed/tasks.json` запускают сборку с `-g` и QEMU через
`compiler/tools/luch_zed.py`. После сообщения о готовности профиль
`Luch: attach to QEMU (TCP)` подключает GDB к `127.0.0.1:3335`.
Процесс QEMU завершается через Ctrl+C в терминале задачи. Поддержка
удалённого адреса описана в `.zed/README.md`.

Прошли проверки публикации ELF после запуска сервера и сохранения ELF
при занятом порте. На Windows подтверждены сборка прошивки, подключение
Zed через GDB и TCP, остановка в `calc.luch`, шаг и просмотр `result`.

По ревью добавлены таймаут сборки, выбор GDB через PATH, `python3`,
относительные пути DWARF по `LUCH_DEBUG_ROOT` и отладочные проверки
по маркерам исходников.
