# R-F4DISCOVERY-DEBUG-1: Тестовая прошивка Luch для STM32F4Discovery

## Problem

Нужен автономный образ для STM32F407VGT6 платы STM32F4Discovery, на котором
можно проверить загрузку через внешний ST-Link, breakpoint по строке Luch,
step/next/finish, backtrace и значения локальных/глобальных переменных. Общий
`flash` runtime рассчитан на F427 и жёстко проверяет стек `0x20030000`; у F407
основная SRAM заканчивается на `0x20020000`.

## Goals

- Собрать ELF с DWARF 4 и соответствующий BIN из исходника Luch с `-O0`.
- Использовать flash `0x08000000` (1 МБ), SRAM `0x20000000` (128 КБ) и
  начальный стек `0x20020000`.
- Мигать LD3–LD6 на PD13/PD12/PD14/PD15 от SysTick при HSI 16 МГц.
- Дать предсказуемые значения аргументов, locals и static для GDB.
- Зафиксировать OpenOCD/GDB-команды и однозначное подключение внешнего ST-Link.

## Non-goals

- Новый target/profile компилятора и изменение общего runtime.
- Настройка HSE/PLL, прерывания, RTOS, UART, SWO и периферия кроме GPIOD/SysTick.
- Подтверждение физического запуска без доступной платы и внешнего ST-Link.

## Repo context and affected files

Новый самостоятельный пример `examples/f4discovery-debugger/` содержит
`main.luch`, `build.sh`, `openocd.cfg`, `session.gdb`, `verify.gdb`, README и
локальные `runtime/{startup.c,vectors.S,flash.ld}`. Стартовый C-код включает
существующий `compiler/runtime/startup.c`; векторы соответствуют F407, linker
script — официальной карте F407VGTx. Сборка использует штатный компилятор для
получения отладочного LLVM IR, затем те же LLVM 23.1-инструменты напрямую,
потому что `FirmwareBuilder` не принимает стек F407.

## Constraints and assumptions

- Цель — STM32F407G-DISC1 / STM32F4DISCOVERY с STM32F407VGT6 (MB997).
- После полного сброса используются HSI 16 МГц и делители 1; PLL не настраивается.
- Внешний ST-Link подключается к P2-37/PA14 (SWCLK), P2-40/PA13 (SWDIO),
  GND и 3V reference; NRST доступен на P1-6. Обе перемычки CN3 сняты.
- CN2 — выход встроенного ST-Link для внешней цели, не рекомендуемый вход для
  отладки MCU на Discovery. Питание платы отдельно через CN1.
- Запись образа стирает соответствующие сектора flash; пользователь сохраняет
  нужную прежнюю прошивку самостоятельно.

## Approach

`main` инициализирует четыре LED как push-pull outputs и SysTick на 0,5 с при
номинальном HSI. Бесконечный цикл вызывает отдельную функцию с i8/bool/float/
i32 locals, обновляет static-счётчики и выводит двоичный младший счётчик на LED.
Ожидание ограничено и при неправильных RCC-настройках включает красный LED.
`verify.gdb` проверяет останов, step, next, finish, backtrace и значения в QEMU;
QEMU является проверкой процессорного кода/DWARF, не GPIO или ST-Link.

## Alternatives considered

- Общий F427 runtime с `--runtime`: отклонён из-за неверного hard-coded стека.
- Изменение компилятора и новый F407 profile: избыточно для одной прошивки.
- RAM/QEMU-профиль на плате: не проверяет запись и запуск из flash.
- Подключение к CN2: отклонено по схеме; используются прямые выводы P1/P2.

## Risks

- Неверные или отличные от HSI часы: программа сообщает красным LED и завершает
  основной цикл; полный reset восстанавливает предполагаемое состояние.
- Конфликт двух ST-Link: обе перемычки CN3 должны быть сняты до подключения.
- 3V ST-Link может быть только VTref, а не источником питания: плата питается
  отдельно; не подавать второй источник 3V.
- QEMU не моделирует светодиоды и физический probe: аппаратный PASS остаётся за
  пользователем и явно не заявляется как выполненный.

## Verification

1. `examples/f4discovery-debugger/build.sh` в Ubuntu 22.04/WSL с LLVM 23.1.
2. Проверить ELF32/ARM, SP=`0x20020000`, reset в `0x08000000`, BIN/ELF и DWARF.
3. `llvm-dwarfdump --verify` — без ошибок.
4. Запустить BIN в `netduinoplus2` через flash/alias loaders и выполнить
   `verify.gdb`: breakpoint, locals, step/next/finish, backtrace, static.
5. На плате: OpenOCD `load`, `verify_image`, reset/halt и ручной `session.gdb`;
   визуально проверить переключение четырёх LED.

## Acceptance criteria

- Исходник компилируется, образы создаются воспроизводимой командой.
- Адреса памяти и векторы соответствуют F407, DWARF валиден.
- Автоматический GDB-прогон выполняет все проверки.
- README содержит распиновку P1/P2, CN3, питание, прошивку и отладочный сценарий.
- Отсутствие физической проверки явно зафиксировано.

## Result

2026-12-08 на физической STM32F407VGT6 (`0x413`, Rev Z) через внешний ST-Link
V2J46M31 сохранён полный backup flash, тестовый BIN записан и проверен.
OpenOCD с официальными скриптами и GDB подтвердили совпадение flash с ELF,
breakpoints, step/next/finish, backtrace и значения. SysTick и GPIOD прошли
проверку `0x1000 → 0x2000` и free-run. ST-LINK GDB server после `load` дважды
потерял target при своём Under Reset и для этой платы не используется.

## Changelog

- 2026-12-08: updated — добавлены результаты физического ST-Link/GDB запуска,
  backup и ограничение ST-LINK GDB server.
- 2026-12-08: created — сценарий прошивки, F407 runtime, сборка и аппаратное
  подключение для проверки отладчика Luch.
