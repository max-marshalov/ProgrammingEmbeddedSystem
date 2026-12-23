# T-20261206-zed-luch-tasks — `.zed/tasks.json` для компиляции и QEMU

- **Status:** done
- **Spec:** R-ZED-1
- **Blocked by:** none
- **Model:** opencode/deepseek-v4.1-flash-free

## Goal

Дать repo-local задачи Zed, которые собирают текущий `.luch` в LLVM IR, собирают
QEMU-профиль, запускают прошивку в QEMU с воспроизводимыми путями и умеют
остановить сервер.

## Scope

- `.zed/tasks.json` в корне репозитория.
- `zed-luch/scripts/{build-current,build-qemu,start-qemu,stop-qemu}.sh`.
- `.gitignore` — `.zed/build/` игнорируется.

## Plan

1. [x] Определить переменные: `LUCH_JAR`, `LUCH_LLVM_BIN`; QEMU-путь читается
   `luch_debug.py` из `--qemu`, отдельная обёртка не нужна.
2. [x] Реализовать `build-current.sh`: `java -jar "$LUCH_JAR" "$ZED_FILE" -o
   .zed/build/<stem>.ll`; создать каталог и объяснить отсутствие JAR.
3. [x] Реализовать `build-qemu.sh`: собрать
   `compiler/src/test/resources/debugger/main.luch` с `--profile qemu -g
   --runtime compiler/runtime --llvm-bin "$LUCH_LLVM_BIN" -o
   .zed/build/firmware.bin`; проверить JAR и LLVM.
4. [x] Реализовать `start-qemu.sh`: запустить
   `luch_debug.py .zed/build/firmware.elf --serve 3334`; bind только loopback.
5. [x] Реализовать `stop-qemu.sh`: завершить `luch_debug.py --serve 3334` и
   `qemu-system-arm` по шаблону командной строки.
6. [x] Добавить задачи в `.zed/tasks.json`: IR, QEMU build, QEMU start/stop,
   OpenOCD, F4 build; `cwd = "$ZED_WORKTREE_ROOT"`, без абсолютных путей.
7. [x] Проверить IR-задачу на `examples/f4discovery-debug-lab/main.luch`, QEMU build/start/stop.
   Проверено 2026-12-24: IR, QEMU build/start/stop (3334, 3335) и OpenOCD.

## Current state (2026-12-24)

- Скрипты созданы и исполняемые; `bash -n` проходит.
- `build-qemu.sh` передаёт `--runtime`, потому что JAR запускается из корня
  репозитория, а не из `compiler/`.
- QEMU-задача не запускает отладчик; для отладки нужен отдельный
  `start-qemu.sh` и debug-конфигурация из T-20261206-zed-luch-debug.
- `.zed/build/` уже в `.gitignore`.
- F4-задачи вызывают существующие `examples/f4discovery-debugger/build.sh` и
  `examples/f4discovery-debug-lab/build.py`.
- IR-задача собирает `examples/f4discovery-debug-lab/main.luch` после staging
  `build/rtos_debug.luch` задачей `build.py`; QEMU-сборка находит LLVM в `PATH`
  и создаёт `.elf`/`.bin`.

## Acceptance

- Из корня проекта IR-задача компилирует текущий `.luch` в `.zed/build/*.ll`.
- QEMU-задача собирает `.zed/build/firmware.bin` и `firmware.elf`; start-задача
  поднимает `netduinoplus2` с loopback gdbstub.
- Stop-задача завершает QEMU-процесс; PID-файл не создаётся.
- Пути настраиваются env-переменными и fallback на `PATH`; внутри `.zed/tasks.json` нет абсолютных путей пользователя.

## Non-goals

- Отладка (отдельная задача T-20261206-zed-luch-debug).
- Кросс-платформенный установщик компилятора.
- Изменение CLI компилятора.

## Final available checks (2026-12-24)

- `bash -n` для всех шести скриптов проходит; `build-qemu.sh` и `start-qemu.sh` находят LLVM в `PATH`.
- `.zed/tasks.json` парсится как JSON; задачи IR на `examples/f4discovery-debug-lab/main.luch`, QEMU build/start/stop (3334 и 3335) и OpenOCD проверены.
