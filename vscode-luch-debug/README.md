# Luch Debug для VS Code

Расширение останавливает программу на строке `.luch`, показывает стек, аргументы и локальные переменные и выполняет пошаговую отладку через GDB. В управляемом QEMU можно следить за статическими переменными и строить график во время исполнения. Тип отладки в `launch.json` — `luch`. Адаптер написан на Kotlin и запускается на JVM 17+. Языковая подсветка Luch устанавливается отдельно по желанию.

## Установка и первый запуск

Для стенда SDK-1.1M с FT2232 и STM32F427 используйте готовые профили JTAG. Порядок первой прошивки, подключения к работающей программе и проверки по точке останова приведён в [руководстве по SDK1](SDK1.md).

1. В VS Code Desktop откройте **Extensions → … → Install from VSIX…** и выберите `vscode-luch-debug-0.1.12.vsix`. Для установки из терминала выполните `code --install-extension vscode-luch-debug-0.1.12.vsix`.
2. Откройте корень этого репозитория в доверенном окне. Для **Luch · QEMU (Live Expressions)** нужны собранный JAR компилятора, Java 17+, Python 3, QEMU с `qemu-system-arm`, ARM-совместимый GDB и LLVM toolchain проекта. В WSL откройте репозиторий командой `code .` из дистрибутива и установите VSIX для WSL. Инструменты ищутся на машине, где работает Extension Host.
3. Соберите компилятор по инструкции в `compiler/README.md`. Для сборки прошивки нужны `clang`, `ld.lld` и `llvm-objcopy` одной версии **LLVM 23.1.x**. В Linux добавьте каталог инструментов в `PATH` (на проверенном стенде это `/usr/lib/llvm-23/bin`). В Windows задача F5 передаёт компилятору `--llvm-bin` с путём `.tools/llvm-23.1/bin` в корне проекта. Распакуйте туда Windows-инструменты LLVM или укажите свой каталог после `--llvm-bin` в блоке `windows.args` файла `.vscode/tasks.json`. Для Live Expressions сделайте `llvm-dwarfdump` доступным через `PATH` или `live.dwarfdumpPath`.
4. В **Run and Debug** выберите **Luch · QEMU (Live Expressions)** и нажмите **F5**. VS Code соберёт тестовое приложение с DWARF и остановится в `main`. Поставьте точку останова в `increment`, продолжите и посмотрите `local` в **Variables**. Клавиши F10, F11 и Shift+F11 выполняют шаг через вызов, вход и выход.
5. Откройте **Luch Live Expressions**, добавьте `counter`, `sample.values[1]`, `sample.fraction` и `counter*2`. Уберите точку останова и продолжите. У счётчика появятся новые значения со статусом `RUNNING`. **Pause / resume sampling** управляет опросом. Кнопка Pause на панели отладчика останавливает CPU.

## Профили запуска

Контейнер **Luch Debug** в Activity Bar показывает профили каждой папки workspace. Меню дерева позволяет создать профиль из шаблона, изменить, скопировать, удалить или запустить его. Редактор сохраняет изменения в `.vscode/launch.json` и сохраняет комментарии и дополнительные поля. **Test connection** проверяет заголовок ARM ELF, пути и версии инструментов. Для внешнего сервера проверка открывает TCP-соединение. Состояние ядра подтверждает GDB при запуске сеанса.

Пример запуска уже собранного образа в управляемом QEMU:

```json
{
  "name": "Luch QEMU",
  "type": "luch",
  "request": "launch",
  "program": "${workspaceFolder}/compiler/target/luch-live-demo.elf",
  "cwd": "${workspaceFolder}",
  "server": { "kind": "qemu", "mode": "managed" },
  "stopOnEntry": true,
  "runToEntryPoint": "main",
  "live": { "enabled": true, "intervalMs": 200 }
}
```

Для внешнего сервера запустите прежний CLI, например
`python3 compiler/tools/luch_debug.py compiler/target/luch-live-demo.elf --serve 3334`.
Откройте соответствующий ELF. Такой же профиль подходит удалённому серверу
OpenOCD через доверенный туннель, с `server.kind` равным `openocd` и адресом
локального конца туннеля. Параметр `haltOnAttach` явно разрешает останов при подключении.

```json
{
  "name": "Luch remote",
  "type": "luch",
  "request": "attach",
  "program": "${workspaceFolder}/compiler/target/luch-live-demo.elf",
  "gdbPath": "gdb-multiarch",
  "server": { "kind": "qemu", "mode": "external", "gdbAddress": "127.0.0.1:3334" },
  "haltOnAttach": true
}
```

Шаблон **Luch · STM32F4Discovery** использует `examples/f4discovery-debugger/openocd.cfg`. Соберите ELF по инструкции этого примера. Управляемый OpenOCD слушает loopback. Запуск без записи сравнивает read-only секции ELF с образом. При выборе `flashOnLaunch` расширение запрашивает подтверждение. **Build and Reload Firmware** использует `preLaunchTask` профиля. **Flash and Verify Firmware** завершает свою сессию после проверки. Итоговое состояние физического CPU после разъединения зависит от настроек сервера. Для Attach разрешены только существующий сервер и подключение с остановом.

В этом репозитории выберите **Luch · F4 Discovery (ST-Link)** и нажмите **F5**. Расширение запускает OpenOCD на `127.0.0.1:3333`, а **Shift+F5** закрывает его. Если в отдельном терминале уже работает `flash-and-serve.ps1`, сначала завершите тот сеанс и нажмите **Ctrl+C** в терминале. В Windows расширение находит OpenOCD в PATH или в установленном под `C:\ST` STM32CubeIDE. Для нестандартного пути задайте `luch.debug.openocdPath`.

| Поле | Назначение |
|---|---|
| `program`, `cwd`, `preLaunchTask` | ELF, рабочий каталог и штатная задача VS Code перед запуском. |
| `gdbPath`, `luch.debug.javaPath` | Путь к ARM GDB в профиле и к Java в настройках машины. |
| `luch.debug.gdbPath`, `openocdPath`, `qemuPath`, `llvmBin`, `svdFiles` | В группе настроек Luch Debug задаются инструменты и соответствие устройств файлам SVD. Значения из профиля имеют приоритет. |
| `server.executable`, `server.python`, `server.llvmBin`, `server.bin` | Переопределения QEMU, интерпретатора существующего CLI, каталога LLVM и BIN. По умолчанию BIN лежит рядом с ELF. |
| `server.configFiles`, `server.gdbPort`, `server.startupTimeoutMs` | Скрипты управляемого OpenOCD, порт GDB и время ожидания готовности. По умолчанию для OpenOCD это 30 секунд. |
| `stopOnEntry`, `runToEntryPoint` | После настройки точек остановиться при подключении или дойти до указанного символа. |
| `resetMode`, `verifyFlash`, `disconnectPolicy` | В OpenOCD значение `system` выполняет `reset halt` при запуске. При записи прошивки адаптер повторяет сброс после передачи и запрошенной сверки секций, чтобы запустить новый образ с исходными настройками тактирования. Варианты политики выхода — `leaveHalted` и `resume`. |
| `sourceFileMap` | DWARF-префикс → путь на машине редактора, например `{"/mnt/c/":"C:/"}` для Windows. |
| `device`, `svdPath` | Профиль карты SRAM `STM32F407VG` и локальный файл CMSIS-SVD. |
| `live` | `enabled`, период 100–5000 мс, `historySeconds` (1–3600), `maxBytesPerCycle` (по умолчанию 1024), `maxReadRequestsPerCycle` (16), `dwarfdumpPath`. |

## Значения и окна

Кнопка ▶ в дереве **Luch Debug → Debug Configurations** запускает профиль из этой строки. F5 использует профиль, выбранный в штатном **Run and Debug**. Для платы выберите **Luch · F4 Discovery (ST-Link)**. Когда этот сеанс активен, в **Luch Debug** появляются **Luch CPU Registers**, **Luch Live Expressions** и **Luch Peripherals**. Штатные стек, Watch и Variables открываются через Ctrl+Shift+D.

Обычный **Watch** использует контекст выбранного кадра при останове. **Live Expressions** разрешает адреса из ELF через LLVM. Поддерживаются статические скаляры, фиксированные индексы, поля структур, скобки, сложение, вычитание, умножение и деление. Kotlin-адаптер использует правила скалярных операций компилятора. Например, `4294967295u32 + 1u32` даёт `0` типа `u32`, а `sample.fraction * 2.0` даёт `3.0` типа `float`. Адрес отображается у объектов в памяти. Целые поступают в UI строками, включая 64-битные. Локальные значения на стеке, разыменование указателей и вызовы функций недоступны для фонового опроса. Если имя неоднозначно, строка показывает причину.

**Luch Live Plot** и CSV используют историю той же сессии, что и таблица. Набор выражений и форматы сохраняются для папки и профиля. График поддерживает масштабирование, курсор, единицы, минимум, максимум, среднее и фиксацию отображения. Общая история по умолчанию хранит 60 секунд, с ограничениями 10 000 пакетов и расчётным бюджетом 16 МиБ. Скрытие последней панели снимает подписку. При смене ELF адреса вычисляются заново. **Memory Browser** открывает отдельные вкладки для адресов и статических символов. Страница до 256 байт отображается в hex и ASCII, с группировкой по 8/16/32/64 бит. Недоступные байты отмечены `??`. Страницу можно сохранить. В managed QEMU флажок Live refresh включает чтение работающей SRAM. Запись требует остановки и подтверждения, после неё выполняется обратное чтение. **Write SRAM** требует подтверждения адреса и количества байтов. CPU-регистры доступны в **Luch CPU Registers** и **Variables → CPU Registers**, дизассемблирование — в штатном **Disassembly View**.

**Luch Peripherals** загружает SVD с диска и показывает поля, перечисления, ограничения доступа и избранное. На остановленной STM32F407VG можно прочитать регистры конфигурации и данных GPIO A–I, а также регистры тактирования RCC. Адаптер сверяет имя, адрес, разрядность и свойства доступа SVD с картой устройства. Для остальных регистров дерево показывает причину ограничения. Сообщения GDB доступны в **Luch Target**.

## Границы проверки

### Панели и команды в Windows

| Что посмотреть | Как открыть |
|---|---|
| Значение `debug_ticks` во время исполнения на F4 | Запустите **Luch · F4 Discovery (ST-Link)**, продолжите исполнение и добавьте `debug_ticks` в **Live Expressions**. Этот профиль опрашивает SRAM через локальный Tcl-канал OpenOCD каждые 200 мс. Число видно рядом с именем и в поле **Value** раскрытой строки. |
| Точка останова во время исполнения | Щёлкните на поле слева от исполняемой строки. Для обновления точек адаптер кратко приостанавливает ядро и продолжает исполнение. Если в это время сработала другая точка, её останов остаётся видимым. |
| Локальная `leds` из демонстрационной прошивки | Остановитесь внутри `main` на записи в `GPIOD_BSRR` после вычисления `leds`. Откройте **Run and Debug → Variables → Locals** или **Watch**. Для графика используйте статическую переменную. |
| Live Plot и CSV | Меню **More… → Open plot** или **Export CSV** в Live Expressions. Пометка **(last)** у значения означает последнюю удачную выборку. Пропущенные измерения образуют разрыв на графике. |
| Плата, программатор и соединение | Карандаш рядом с профилем → **Target Manager**. Пресеты F407 для ST-Link, CMSIS-DAP и J-Link задают OpenOCD-скрипты и интерфейс. Во вкладке **Debugger** доступны собственные пути и конфигурационные файлы. |
| Сборка и запуск | **Build Profile** позволяет выбрать задачу **Luch: Build F4 Discovery firmware**. **Flash and Verify Firmware** записывает ELF. В палитре **Luch Debug** также доступны Reset, Restart и Attach. |
| CPU, периферия и ассемблер | В контейнере **Luch Debug** раскройте **CPU Registers** или **Peripherals**. Управляемый профиль F407 ищет локальный SVD рядом с OpenOCD от CubeIDE. Для другой установки задайте `svdPath`. Дизассемблер открывается из заголовка CPU Registers при остановленном ядре. |
| Fault Analyzer | При останове отображаются SCB-регистры Cortex-M4, флаги причин, MMFAR/BFAR при установленном бите валидности. При доступном EXC_RETURN и стеке показываются сохранённые PC/LR и строка исходника. |
| RTOS Viewer | Нижняя панель VS Code. На SDK1 RTOS Selftest и F4 Discovery RTOS Viewer вкладка Dashboard показывает загрузку системы, доли задач и назначения контекста в секунду за последние 30 секунд. Tasks, Timeline и Events показывают состояния, стек и события. Record сохраняет JSONL, Open recording воспроизводит графики без платы. При останове доступен снимок Luch RTOS v1 через GDB с Python. |
| SWO / RTT Trace | Нажмите **Connect Trace**. Можно подключить готовый локальный TCP-поток либо выбрать **Configure paused F4 via OpenOCD**. Для RTT нужен управляющий блок SEGGER RTT и данные в канале 0. Для SWO нужны подключённый SWO, поддержка probe, известные частоты и прошивка с включённым ITM и синхропакетами. Декодер ожидает несформатированный поток ITM, показывает стимульные и DWT-пакеты с временем приёма на хосте. Буфер хранит 256 строк. [Команды RTT](https://openocd.org/doc/html/General-Commands.html), [настройка TPIU и SWO](https://openocd.org/doc/html/Architecture-and-Core-Commands.html). |

| Цель | Каналы | Проверка |
|---|---|---|
| QEMU `netduinoplus2`, managed | GDB/MI2 для управления, отдельный QMP для фонового чтения SRAM | Реальный Luch ELF, точки останова, шаг, стек, регистры, чтение счётчика во время исполнения. |
| Внешний QEMU, attach | GDB remote через TCP | Проверен в отдельном Windows Extension Host с QEMU в Ubuntu 22.04. Наблюдение доступно при останове. |
| STM32F407VG, OpenOCD/ST-Link | GDB remote, managed или external. В явно выбранном managed-профиле Live SRAM используется отдельный Tcl-канал. | Две разные выборки RUNNING проверены на имитаторе. При потере Tcl обычная отладка через GDB доступна. Оценка влияния опроса на физическую плату требует измерения GPIO heartbeat. |

Отдельной приёмки требуют аппаратные watchpoint, периферийные записи, fault/RTOS/SWO и live-write. Открытие браузерного VS Code без Extension Host для запуска JVM не поддерживается.

## Сборка и тестирование

Из каталога `vscode-luch-debug`, с Maven, Node и упаковщиком Microsoft VSCE:

```sh
mvn -f adapter/pom.xml package
npm ci --ignore-scripts
npm test
npx --yes --package=@vscode/vsce@3.6.2 -- vsce package --skip-license
```

Из корня репозитория в Linux/WSL с собранным компилятором и установленными LLVM, GDB и QEMU:

```sh
export LUCH_LLVM_BIN=/usr/lib/llvm-23/bin
python3 vscode-luch-debug/test/qemu_session.py
python3 vscode-luch-debug/test/offline.py
python3 vscode-luch-debug/test/endurance.py --cycles 30 --seconds 3600 --report vscode-luch-debug/adapter/target/soak-result.json
```

Расширение использует Gson 2.9.1, Kotlin stdlib 2.4.21 и JetBrains annotations 13.0 под Apache License 2.0. Текст лицензии прилагается в `THIRD-PARTY-APACHE-2.0.txt`. Библиотека Microsoft jsonc-parser 3.3.1 поставляется со своей MIT-лицензией в `node_modules/jsonc-parser/LICENSE.md`. Java, GDB, OpenOCD, Python, LLVM и QEMU устанавливаются отдельно.
