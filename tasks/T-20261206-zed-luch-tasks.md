# T-20261206-zed-luch-tasks — `.zed/tasks.json` для компиляции и QEMU

- **Status:** backlog
- **Spec:** R-ZED-1
- **Blocked by:** согласование плана R-ZED-1
- **Model:** opencode/deepseek-v4.1-flash-free

## Goal

Дать repo-local задачи Zed, которые собирают текущий `.luch` в LLVM IR, собирают
QEMU-профиль и запускают прошивку в QEMU с воспроизводимыми путями и
диагностикой ошибок.

## Scope

- `.zed/tasks.json` в корне репозитория.
- `editors/zed-luch/scripts/luch-compile.sh`, `luch-qemu-build.sh`,
  `luch-qemu-run.sh` (плюс Windows-вариант или документированный WSL-путь).
- `.gitignore` — игнорировать `.zed/build/`, если ещё не игнорируется.

## Plan

1. [ ] Определить переменные и приоритет: `LUCH_BIN`, `LUCH_LLVM_BIN`,
   `LUCH_QEMU`; по умолчанию искать `compiler/dist/linux/luch/bin/luch` и
   `compiler/dist/windows/luch/luch.exe`.
2. [ ] Реализовать `luch-compile.sh`: `luch "$ZED_FILE" -o .zed/build/<stem>.ll`;
   создать каталог, проверить код возврата и напечатать понятную ошибку.
3. [ ] Реализовать `luch-qemu-build.sh`: собрать корневой `main.luch` с
   `--profile qemu --llvm-bin "$LUCH_LLVM_BIN" -o .zed/build/firmware.bin`;
   проверить появление `firmware.elf`; если `$ZED_FILE` не `main.luch`, явно
   объяснить ограничение QEMU-профиля.
4. [ ] Реализовать `luch-qemu-run.sh`: запустить `qemu-system-arm -M
   netduinoplus2 -display none -monitor none` с двумя `-device loader` для
   `.bin` по адресам `0x00000000` и `0x20000000`.
5. [ ] Добавить задачи в `.zed/tasks.json`: IR, QEMU build, QEMU run; задать
   `cwd = "$ZED_WORKTREE_ROOT"`, `save` и `reveal` разумно, без абсолютных
   путей пользователя.
6. [ ] Проверить на `examples/main.luch`: IR-задача и QEMU-задача; зафиксировать
   команды и результат.

## Acceptance

- Из корня проекта IR-задача компилирует текущий `.luch` в `.zed/build/*.ll`.
- QEMU-задача собирает `.zed/build/firmware.bin` и `firmware.elf` и запускает
  образ в `netduinoplus2`.
- Для не-`main.luch` QEMU-задача выдаёт понятное сообщение, а не молчаливый
  провал.
- Пути настраиваются env-переменными; внутри `.zed/tasks.json` нет абсолютных
  путей пользователя.

## Non-goals

- Отладка (отдельная задача T-20261206-zed-luch-debug).
- Кросс-платформенный установщик компилятора.
- Изменение CLI компилятора.
