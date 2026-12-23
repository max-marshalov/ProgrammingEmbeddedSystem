# Отладка Luch в Zed через TCP

Откройте в Zed корень `ProgrammingEmbeddedSystem`. Установите Python 3
(команда `python3` в PATH), LLVM 23.1 и `qemu-system-arm`. Для отладки нужен GDB
с поддержкой ARM и DAP. Zed ищет `gdb` в PATH. Если подходящий бинарник имеет
другое имя, укажите его абсолютный путь в `gdb_path` в [debug.json](debug.json)
или сохраните путь в пользовательской настройке `dap.GDB.binary`.

| Окружение | Пример бинарника |
|---|---|
| Debian / Ubuntu | `/usr/bin/gdb-multiarch` |
| Linux с мультиархитектурным GDB | `/usr/bin/gdb` |
| MSYS2 UCRT64 | `C:/msys64/ucrt64/bin/gdb-multiarch.exe` |
| Arm GNU Toolchain с поддержкой DAP | `arm-none-eabi-gdb` или `arm-none-eabi-gdb.exe` в каталоге toolchain |

Если Zed сообщает `No such file or directory (os error 2)`, проверьте, что
выбранный бинарник запускается с `--version` в окружении Zed.

Соберите компилятор по [инструкции](../compiler/README.md). Задача ищет
локальный пакет, `luch` в PATH или JAR из `compiler/target`. Переменная
`LUCH_BIN` позволяет выбрать другой исполняемый файл. Если LLVM или QEMU
установлены вне PATH, задайте `LUCH_LLVM_BIN` (каталог инструментов LLVM)
и `LUCH_QEMU` (путь к исполняемому файлу) в окружении, из которого запущен Zed.

## Запуск и проверка

1. Через `task: spawn` запустите **Luch: start QEMU debug demo**. Для своей
   программы откройте её `main.luch` и выберите
   **Luch: start QEMU debug server for current main.luch**. При смене файла
   снова вызовите `task: spawn`. Обычный `task: rerun` использует прежний
   `$ZED_FILE`. Для сочетания клавиш с обновлением контекста задайте в
   `keymap.json` действие `["task::Rerun", {"reevaluate_context": true}]`.
2. Дождитесь строки `GDB server: 127.0.0.1:3335`. Оставьте терминал задачи
   открытым. В демонстрации откройте
   [calc.luch](../compiler/src/test/resources/debugger/calc.luch) и поставьте
   точку на строке 18.
3. Через `debugger: start` запустите **Luch: attach to QEMU (TCP)**.
   Нажмите **Continue**. На строке 18 аргумент `arg` должен равняться 3.
   **Step Into** должен открыть строку 4 в вызываемой функции. На строке 8
   проверьте `count = 3` и `enabled = true`. **Step Over** переводит выполнение
   на строку 10, где `enabled = false`. Проверьте стек и **Step Out**.
4. Завершите отладочную сессию в Zed. Остановите QEMU через **Ctrl+C** в
   терминале задачи. После редактирования исходника повторите запуск задачи
   и подключение.

Задача собирает прошивку с `-g`, проверяет пару BIN/ELF и публикует ELF
текущего сеанса в `.zed/build/tcp/firmware.elf`. Сборка прошивки ограничена пятью минутами. Временные файлы сборки
удаляются при выходе из задачи. Порт одинаковый для обеих задач, поэтому
на одном компьютере используйте один такой сеанс за раз.

Если gdbstub уже запущен на другой машине, скопируйте профиль и укажите
в `target` его `host:port`, а в `program` — локальный ELF от запущенной
прошивки. При использовании Zed на Windows и инструментов в WSL проверьте,
что пути из DWARF сопоставляются с открытой копией проекта. Самый простой
вариант — запускать GDB и компилятор в том же окружении, где открыт проект
Zed. Встроенный запуск QEMU слушает только `127.0.0.1`.

Профиль **Luch: attach to QEMU (GDB)** использует скрипты расширения
и порт 3334. Профили **F4 Discovery (OpenOCD)** и **F4 Discovery debug lab
(OpenOCD)** подключаются к OpenOCD на порту 3333.
Инструкции для этих профилей находятся в [README расширения](../zed-luch/README.md).
