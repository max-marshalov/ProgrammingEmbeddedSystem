# Проверка отладчика Luch на STM32F4Discovery

Тестовая прошивка для STM32F407G-DISC1 / STM32F4DISCOVERY (MB997,
STM32F407VGT6). Программа написана на Luch, запускается из flash и каждые
номинальные 0,5 с выводит младшие четыре бита счётчика на пользовательские LED:

| Бит | LED | Вывод |
| --- | --- | --- |
| 0 | LD3, оранжевый | PD13 |
| 1 | LD4, зелёный | PD12 |
| 2 | LD5, красный | PD14 |
| 3 | LD6, синий | PD15 |

Светодиоды активны высоким уровнем. Используются HSI 16 МГц и SysTick без
прерываний; точность 0,5 с ограничена точностью HSI. При неподходящих после
сброса настройках RCC или таймауте SysTick программа оставляет включённым LD5.

Для отладки предусмотрены `debug_ticks`, `debug_value`, `debug_enabled` и
функция `debug_sample` с переменными типов `i8`, `bool`, `float` и `i32`.

## Подключение внешнего ST-Link

**Снимите обе перемычки CN3.** Они отключают встроенный ST-Link от целевого
STM32F407. Перед изменением проводки отключите питание.

| Сигнал ST-Link | Типичный 20-pin ST-Link/V2 | Контакт Discovery | Вывод MCU |
| --- | --- | --- | --- |
| SWDIO | 7 | **P2-40** | PA13 |
| SWCLK | 9 | **P2-37** | PA14 |
| GND | 4, 6, 8, …, 20 | **P2-49 или P2-50** | GND |
| VTref / VDD sense | 1; на оригинальном ST-LINK/V2 также 2 | **P2-3 или P2-4** | 3V |
| NRST | 15 | **P1-6** | NRST |
| SWO, не требуется | 13 | P1-26 | PB3 |

Для ST-Link с другим разъёмом ориентируйтесь на названия сигналов, а не номера
контактов. Для прилагаемой OpenOCD-конфигурации подключите SWDIO, SWCLK, GND,
VTref и NRST; SWO не нужен. Контакт 3V здесь — **опорное напряжение интерфейса,
а не питание платы**. Подайте питание на Discovery отдельно через mini-USB **CN1**; не
подключайте одновременно независимый источник 3,3 В к P2.

**Не используйте шестиконтактный CN2 для этого подключения.** По UM1472 и
схеме MB997 это выход встроенного ST-Link для прошивки внешней платы. Для
внешнего ST-Link, отлаживающего MCU на самой Discovery, выше указаны прямые
выводы целевого процессора.

Источники: [ST UM1472 Rev 9](https://www.st.com/resource/en/user_manual/um1472-discovery-kit-with-stm32f407vg-mcu-stmicroelectronics.pdf),
[схема MB997 E-01](https://www.st.com/resource/en/schematic_pack/mb997-f407vgt6-e01_schematic.pdf).

## Сборка

Проверенный путь — Ubuntu 22.04/WSL с JDK 17+, LLVM 23.1 и уже собранным
`compiler/target/compiler-0.1.0-SNAPSHOT.jar`. Из корня репозитория:

```bash
export LUCH_LLVM_BIN=/usr/lib/llvm-23/bin
bash examples/f4discovery-debugger/build.sh
```

Если JAR находится в другом месте, задайте `LUCH_JAR`. Результат:

- `examples/f4discovery-debugger/build/f4discovery-debugger.elf` — символы и
  DWARF 4 для GDB;
- `examples/f4discovery-debugger/build/f4discovery-debugger.bin` — образ для
  программатора.

Скрипт проверяет ELF32/ARM, начальный стек `0x20020000`, reset vector во flash
и корректность DWARF. Общий `FirmwareBuilder` не используется: его flash-профиль
жёстко ожидает стек F427 `0x20030000`. Локальный runtime примера задаёт для
F407 1 МБ flash, 128 КБ основной SRAM и правильную таблицу векторов.

## Прошивка и GDB через внешний ST-Link

**Загрузка стирает соответствующие сектора flash. Сохраните прежнюю нужную
прошивку заранее.**

Запустите OpenOCD на машине с доступом к USB ST-Link. Перед этим один раз
запишите образ через STM32CubeProgrammer:

```bash
cd examples/f4discovery-debugger
STM32_Programmer_CLI -c port=SWD -w build/f4discovery-debugger.bin 0x08000000 -v -rst
```

Вместо STM32CubeProgrammer можно использовать OpenOCD:

```bash
openocd -f openocd.cfg -c "program build/f4discovery-debugger.elf verify reset exit"
```

Затем оставьте OpenOCD работать:

```bash
openocd -f openocd.cfg
```

Для Windows удобнее нативный OpenOCD; тогда проброс USB в WSL не требуется.
Проверенный путь использует OpenOCD, а не ST-LINK GDB server: на этой плате
последний после `load` переводил probe в Under Reset и терял target.

Во втором терминале из того же каталога запустите ARM-совместимый GDB:

```bash
gdb-multiarch build/f4discovery-debugger.elf -x session.gdb
```

Подойдёт также `arm-none-eabi-gdb`. Сценарий подключается к `:3333`, сравнивает
секции с flash, устанавливает начальные SP/PC и останавливается на
`main.luch:46`. Он не перезаписывает образ и не использует Under Reset.

Ожидаемые значения на первом останове:

```gdb
info args
# value = 0

info locals
# signed_value = -4, enabled = true, fraction = 1.5, count = 0

next
print enabled
# false

finish
next
print result
# 2

next
print debug_value
# 2

next
print debug_ticks
# 1

backtrace
# debug_sample/main/Reset_Handler — до finish; после finish — main/Reset_Handler

continue
```

Для повторного останова используйте `break main.luch:46` и `continue`. В Watch
можно добавить `debug_ticks`, `debug_value`, `debug_enabled`. Для отладки всегда
открывайте ELF той же сборки, а не отдельный BIN.

## Проверка на физической плате

На STM32F407VGT6 (`Device ID 0x413`, Rev Z) через внешний ST-Link V2J46M31
выполнены: чтение полного backup flash, запись и verify BIN, сравнение flash с
ELF в GDB, breakpoint, `step`, `next`, `finish`, backtrace и чтение переменных.
На двух итерациях подтверждены `debug_ticks = 1 → 2`, `debug_value = 3` и
GPIOD `0x1000 → 0x2000`; после снятия breakpoints ODR продолжил меняться.

Прежняя прошивка сохранена в
`hardware-backups/f4discovery-before-luch-debug-20261208.bin`, SHA-256
`24fed1c867af676fc0f0462a34ebb332f18ca20336d33d458940c18c11f73d0e`.

Для повторения аппаратных проверок при запущенном OpenOCD:

```bash
gdb-multiarch build/f4discovery-debugger.elf -x verify-openocd-attached.gdb
gdb-multiarch build/f4discovery-debugger.elf -x verify-openocd-runtime.gdb
```

## Автоматическая проверка без платы

Из корня репозитория в WSL с QEMU и `gdb-multiarch`:

```bash
bash examples/f4discovery-debugger/verify-qemu.sh
```

Сценарий запускает образ из flash-адресов в `netduinoplus2`, затем проверяет
breakpoint по строке Luch, `step`, `next`, `finish`, backtrace до
`Reset_Handler`, значения locals/static и обновление счётчиков. QEMU не
моделирует светодиоды и не проверяет внешний ST-Link; результаты отдельного
физического запуска приведены выше.
