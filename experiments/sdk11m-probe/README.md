# sdk11m-probe — автономные пробы на SDK-1.1M (STM32F427VIT6)

Самостоятельный эксперимент: что можно проверить на реальной плате
**без cLab, HAL и libc** — сброс, тактирование, flash-профиль, UART,
DWARF, исключения и прерывания. Контракт cLab уже измерен в
[`../clab-probe`](../clab-probe); здесь те же вопросы, но на железе и
без загрузчика.

Плата: SDK-1.1M, STM32F427VIT6 (DEV_ID `0x419`), 2 МБ flash, 192 КБ
SRAM + 64 КБ CCM. Отладчик — встроенный FT2232 (`0403:6010`), JTAG и
второй интерфейс как виртуальный COM.

## Что уже проверено

| Вопрос | Результат |
|---|---|
| Состояние после сброса | HSI 16 МГц, PLL выключен, `RCC_CFGR=0` |
| HSE 25 МГц → PLL 168 МГц | работает, `FLASH_ACR=0x705`, APB1 42 / APB2 84 МГц |
| Ускорение 168 против 16 МГц | ≈10.5× на одном и том же коде |
| `delay_ms` на 168 МГц | ошибка +0.038% на 1000 мс |
| USART6 PC6/PC7, 115200 | 512/512 байт без потерь |
| SRAM1/2/3 и CCM | все адреса читаются и пишутся |
| Запуск из flash `0x08000000` | работает, образ 3500 байт |
| Второй банк `0x08100000` | `program` + `verify` успешно |
| DWARF | breakpoint по строке, `next`, `print` работают |
| EXTI15 → NVIC IRQ40 | программный trigger доходит до обработчика |
| Кнопка PC15 | активный низкий уровень, 8 фронтов на 4 нажатия, дребезга нет |
| I2C1, 100 кГц | все семь адресов идентифицированы: OLED, 2×PCA9538, RTC, EEPROM, IMU AG/mag |
| Ethernet PHY | KSZ8081 по MDIO `0x0022:0x1561`; link/autoneg не завершены, LEDs погашены |
| OLED SSD1306 | init/reset работают, текст читается, 94 мс на 100 кГц |
| OLED на 400 кГц | 23 мс на кадр, 5 кадров подряд без ошибок |
| Клавиатура 4×3 | `0x71`, все 12 клавиш, hold 2.7 с; тройки `0+4+8`, `2+6+9`, `3+7+11` без phantom |
| RTC MCP79411 | `0x6F`, время/дата в BCD идут; дрейф ≈ +205 ppm за 120 с |
| RTC alarm/SRAM/EEPROM | alarm 0 сработал; 64 B SRAM и EEPROM `0x57` записаны/восстановлены |
| RTC без VBAT | после снятия питания время теряется |
| IMU LSM9DS1 | `0x6A`/`0x1C`, `WHO_AM_I=0x68/0x3D`; X/Y насыщены, Z/gyro/mag реагируют |
| OLED + клавиатура | 20 чередующихся циклов, 0 ошибок, ~99 мс/цикл |
| Flash + OLED | `09_flash_info` 6428 байт прошит; текущая сборка после I2C-фикса — 6436 байт, перепрошивка не делалась |
| BKPT без отладчика | HardFault с `HFSR.DEBUGEVT=0x80000000`, код 20 (см. HW11) |
| Невалидный адрес | не любое чтение даёт BusFault; см. HW12 |
| `@critical`: PRIMASK | вложенность 0→1→1→1→0, restore на всех модельных выходах |
| `@critical` и EXTI | ISR ждёт выхода; два фронта под маской дают один pending |
| `@critical` и SysTick | тики теряются, `delay_ms` работает; DWT идёт |
| `@critical` и UART | 200 мс маски → ORE, 500 байт теряются |
| Исключения под маской | BusFault/UsageFault → HardFault с `HFSR.FORCED` |

Подробности и статусы — в [`HYPOTHESES.md`](HYPOTHESES.md). Снимок
заводской прошивки (2 МБ) лежит вне репозитория:
`/tmp/opencode/sdk11m-backup/factory-sdk11m.bin`, sha256
`847828ff99d899072a8c0e66bd7b53152edb39003f6ea6a0be0590fb9b60fbc5`.
Заводскую прошивку разрешено заменять; option bytes не трогать.

## Состав

```
include/            регистры и API (board.h, clock.h, uart6.h, trace.h,
                    faults.h, i2c1.h, pca9538.h, oled.h, critical.h,
                    keypad.h, rtc.h, imu.h)
src/                startup, clock, uart6, delay, trace, faults, print,
                    i2c1, pca9538, oled, keypad, rtc, imu
src/probes/         00_identity, 01_clock_ab, 02_trap, 03_badaddr,
                    04_unaligned, 05_irq_sw, 06_button, 07_i2c_scan,
                    08_oled, 09_flash_info, 10_critical_state,
                    11_critical_exit, 12_critical_irq,
                    13_critical_time, 14_critical_uart,
                    15a_critical_bus, 15b_critical_unaligned,
                    15c_critical_trap, 16_i2c_map, 17_keypad,
                    18_rtc, 19_rtc_drift, 20_imu_id, 21_imu_stream,
                    22_imu_regs, 23_imu_fs, 24_bus_mix,
                    25_rtc_misc, 26_imu_orient
ld/                 flash427.ld (2 МБ flash), ram427.ld (всё в RAM)
openocd/            sdk11m-f427.cfg — самостоятельная копия настроек
host/               capture.py, decode_trace.py, run_ram.sh, run_ram.gdb,
                    uart_flood.py, run_ram_uart.sh, rtc_drift.py,
                    imu_stats.py
build/              результаты сборки (не коммитить)
```

## Сборка

```bash
cd experiments/sdk11m-probe

# A: HSI 16 МГц, без PLL
make PROFILE=ram427 CLOCK=hsi16 PROBE=01_clock_ab

# B: HSE 25 → PLL 168 МГц
make PROFILE=ram427 CLOCK=pll168 PROBE=01_clock_ab

# исследование состояния после сброса
make PROFILE=ram427 CLOCK=reset PROBE=00_identity

# flash-профиль
make PROFILE=flash427 CLOCK=pll168 PROBE=00_identity

# I2C-сканер и первая проверка OLED
make PROFILE=ram427 CLOCK=pll168 PROBE=07_i2c_scan
make PROFILE=ram427 CLOCK=pll168 PROBE=08_oled
make PROFILE=flash427 CLOCK=pll168 PROBE=09_flash_info

# @critical: состояние, выходы, IRQ, время, UART, исключения
make PROFILE=ram427 CLOCK=pll168 PROBE=10_critical_state
make PROFILE=ram427 CLOCK=pll168 PROBE=12_critical_irq
make PROFILE=ram427 CLOCK=pll168 PROBE=14_critical_uart
make PROFILE=ram427 CLOCK=pll168 PROBE=15a_critical_bus

# I2C1: карта, клавиатура, RTC, IMU, совместная шина
make PROFILE=ram427 CLOCK=pll168 PROBE=16_i2c_map
make PROFILE=ram427 CLOCK=pll168 PROBE=17_keypad
make PROFILE=ram427 CLOCK=pll168 PROBE=18_rtc
make PROFILE=ram427 CLOCK=pll168 PROBE=19_rtc_drift
make PROFILE=ram427 CLOCK=pll168 PROBE=20_imu_id
make PROFILE=ram427 CLOCK=pll168 PROBE=24_bus_mix
make PROFILE=ram427 CLOCK=pll168 PROBE=25_rtc_misc
make PROFILE=ram427 CLOCK=pll168 PROBE=26_imu_orient
```

`PROFILE` выбирает `ld/<profile>.ld`, `CLOCK` — реализацию
`clock_init()` (`clock_reset.c`, `clock_hsi16.c`, `clock_pll168.c`),
`PROBE` — файл `src/probes/<probe>.c`. Артефакты:
`build/<profile>-<clock>-<probe>/image.elf|.bin|.map`.

## Запуск

### RAM-профиль

В одном терминале:

```bash
openocd -f openocd/sdk11m-f427.cfg
```

В другом:

```bash
host/run_ram.sh build/ram427-pll168-01_clock_ab/image.elf
```

Скрипт поднимает захват UART, через gdb делает `reset halt`, `load`,
запускает образ, ждёт `hw_park`, снимает CCM `0x10000000..0x10008000`
и разбирает трассу. UART-порт по умолчанию —
`/dev/serial/by-id/usb-LMT_Ltd._SDK_1.1M_Debugger-if01-port0`
(обычно `ttyUSB1`); переопределяется `PORT=...`.

### Flash-профиль

```bash
make PROFILE=flash427 CLOCK=pll168 PROBE=00_identity
openocd -f openocd/sdk11m-f427.cfg \
  -c "program build/flash427-pll168-00_identity/image.bin 0x08000000 verify reset exit"
```

Или `make ... flash` — цель сама вызывает OpenOCD. Не запускайте
второй OpenOCD одновременно с первым: FT2232 один.

### UART отдельно

```bash
python3 host/capture.py \
  /dev/serial/by-id/usb-LMT_Ltd._SDK_1.1M_Debugger-if01-port0 10
```

115200 8N1, raw; скрипт чистит входной буфер при открытии, чтобы в
лог не попадали байты предыдущего запуска.

Для `14_critical_uart` нужен duplex-обмен: хост читает строки
`short_ready`/`long_ready` и отправляет по 500 байт. Это делает
`host/uart_flood.py`, а `host/run_ram_uart.sh` запускает его вместе с
gdb:

```bash
host/run_ram_uart.sh build/ram427-pll168-14_critical_uart/image.elf
```

## Трасса в CCM

Заголовок 32 байта:

```
u32 magic = 0x4C554348 ("LUCH")
u32 count
u32 capacity = 2048
u32 crc
u32 state   (2 = закрыта)
u32 reserved[3]
```

Запись 16 байт: `u32 cycles, u32 tag, u32 a, u32 b`.
CRC считается по заголовку (поле `crc` = 0) и `count` записям
нестандартным алгоритмом cLab: XOR `0xFFFFFFFF` после **каждого**
байта, без финального XOR. `state=2` выставляется **до** расчёта CRC —
иначе decoder видит другое состояние и получает mismatch.

```bash
gdb -q -batch \
  -ex 'set architecture armv7e-m' \
  -ex 'target extended-remote :3333' \
  -ex 'monitor halt' \
  -ex 'dump binary memory /tmp/sdk11m-ccm.bin 0x10000000 0x10008000' \
  -ex detach
python3 host/decode_trace.py /tmp/sdk11m-ccm.bin
```

Теги: `BOOT=1`, `CLOCK=2`, `WORK=3`, `DELAY=4`, `UART=5`,
`ERROR=6`, `LED=7`, `DONE=8`, `IRQ=9`, `I2C=10`, `CRITICAL=11`.

## DWARF

```bash
gdb -q build/flash427-pll168-00_identity/image.elf
(gdb) set architecture armv7e-m
(gdb) target extended-remote :3333
(gdb) monitor reset halt
(gdb) load
(gdb) break probe_main
(gdb) continue
```

Проверено: останов на `src/probes/00_identity.c:52`, `info line`,
`next`, `print idcode` (`0x20016419`), breakpoint на строке 73.
Сборка идёт с `-g -gdwarf-4`; для flash-профиля адреса совпадают с
ELF, поэтому отдельная загрузка символов не нужна.

## Тактирование

`clock_reset.c` ничего не настраивает — нужен, чтобы измерить
состояние после сброса. `clock_hsi16.c` оставляет HSI 16 МГц и
выключает PLL. `clock_pll168.c` включает HSE 25 МГц, ждёт HSERDY,
настраивает PLL M=25/N=336/P=2/Q=4, ставит 5 wait states и
переключает SW на PLL. При таймауте HSE остаётся HSI и
`g_clock_fallback=1`.

`clock.c` не доверяет константам: читает `RCC_CFGR`/`RCC_PLLCFGR` и
считает HCLK/APB1/APB2. Поэтому `delay_ms` и BRR USART6 используют
фактическую частоту, а не `BOARD_HCLK_HZ` из cLab-прототипа.

## I2C1 и OLED

I2C1 — PB8/PB9, AF4, внешние подтяжки 10 кОм. Драйвер `i2c1.c`
polled, с таймаутами и восстановлением шины; адреса передаются
7-битными.

| Устройство | 7-битный адрес |
|---|---|
| SSD1306 OLED | `0x3C` |
| PCA9538 (reset OLED) | `0x70`, вывод P0 |
| PCA9538 (клавиатура) | `0x71` |
| MCP79411 RTCC/SRAM | `0x6F` |
| MCP79411 EEPROM | `0x57` |
| LSM9DS1 accel/gyro | `0x6A` |
| LSM9DS1 magnetometer | `0x1C` |

`07_i2c_scan` перебирает `0x08..0x77` и печатает каждый ACK.
`08_oled` делает reset через PCA9538, инициализирует SSD1306,
показывает all-off/all-on/шахматку/текст и измеряет полный кадр:
94 мс на 100 кГц и 23 мс на 400 кГц. Пять кадров подряд на 400 кГц
прошли без ошибок; 100 кГц остаётся безопасным default.

`09_flash_info` — минимальный flash-образ: инициализирует OLED,
показывает `LUCH FLASH / F427 168 MHZ / FLASH PROFILE / RESET <причина>`
и мигает LED1. Полный кадр один, 100 кГц, без тестовых шаблонов.
Собран в 6428 байт, прошит после холодного старта, `verify` и
sha256-сверка чтения прошли. Это проверка того, что flash-профиль
запускается без отладчика и сам инициализирует дисплей. После
исправления ACK в `i2c1.c` текущий исходник собирается в 6436 байт;
этот образ ещё не прошивался, на плате остаётся проверенный 6428.

## Клавиатура, RTC и IMU

`16_i2c_map` — read-only карта шины: он не сбрасывает OLED и не
пишет в PCA9538. `17_keypad` сканирует `0x71` 20 с и печатает
каждое изменение маски. Для каждой строки выбранная линия — выход
с нулём, остальные строки — входы (high-Z), как в руководстве
SDK-1.1M; вариант «все строки — выходы» маскировал третью клавишу.
`keypad.c` сохраняет и восстанавливает исходные config/output.
Нажатия: `id = row*3 + col`, активный низкий; удержание и
мультинажатие видны, дребезга нет. После исправления сканирования
тройки `0+4+8`, `2+6+9`, `3+7+11` и `0+5+6` читались точно, без
phantom-бит (`/tmp/opencode/t15_keypad_fixed.log`). Помните, что
`DWT_CYCCNT` переполняется через 25,56 с на 168 МГц — прогон
ограничен 20 с.

`18_rtc` работает с MCP79411: `0x6F` — RTCC/SRAM, `0x57` — EEPROM.
Секунды/минуты/часы/дата/месяц/год читаются в BCD; `rtc_start()`
снимает `ST`, ждёт `OSCRUN=0`, пишет время и включает `ST`.
Если часы уже идут, время не перезаписывается. `19_rtc_drift`
за 120 с дал оценку **+205 ppm** (`+17,73 с/сутки`) со стандартной
ошибкой ~110 ppm — это быстрый, не лабораторный результат.
`25_rtc_misc` проверил будильник 0 (+5 с), 64-байтное SRAM и
EEPROM `0x57`: запись/чтение/восстановление без расхождений.
Без VBAT время после снятия питания не сохраняется.

`20/21/22/23_imu` работают с LSM9DS1: `0x6A` — accel/gyro,
`0x1C` — магнитометр, `WHO_AM_I=0x68/0x3D`. Конфигурационные
регистры читаются обратно, магнитометр и гироскоп выглядят
правдоподобно. Акселерометр на неподвижной плате даёт вектор около
`(4.08, -1.30, -0.88) g` (проверено на ±2/±8/±16 g, масштабирование
исправно). При наклоне платы X/Y остаются на `+32764/-32764`
(полная шкала ±2 g), а Z, гироскоп и магнитометр реагируют
(`/tmp/opencode/t15_imu_motion2.log`). Это не ориентация и не
ошибка шины: каналы X/Y насыщены или имеют большой offset; для
использования нужен эталонный экземпляр или замена датчика.
`23_imu_fs` — диагностика полной шкалы; `24_bus_mix` 20 раз
чередует полный кадр OLED и сканирование клавиатуры: 0 ошибок,
~99 мс на цикл.

## Ошибки и исключения

`__luch_trap(code)` сохраняет код в `luch_error_code`, печатает
`LANG_ERROR code=...`, пишет событие в трассу, закрывает её, кладёт
код в `R0` и выполняет `BKPT #0`. С отладчиком это останов на BKPT
с `R0=code`; без него BKPT эскалируется в HardFault, и обработчик по
ненулевому `luch_error_code` отличает языковую ошибку от аппаратной.

На standalone эскалация даёт `HFSR.DEBUGEVT=0x80000000`, а не
`FORCED=0x40000000`; `CFSR=0`. Обычный NRST не снимает
`DHCSR.C_DEBUGEN`, поэтому для прогона без отладчика нужно записать
`DHCSR=0xA05F0000` и отсоединиться (или отключить питание).

Аппаратные обработчики печатают `FAULT ...`, CFSR/HFSR/BFAR/MMFAR,
чистят флаги и паркуются. `board_init()` включает
MEMFAULTENA/BUSFAULTENA/USGFAULTENA и `CCR.UNALIGN_TRP`.

## `@critical`: что измерено

`critical.h` — C-модель будущего оператора: `mrs primask`, `cpsid i`,
`msr primask`. Пробы 10–15 проверяют не компилятор luch, а
аппаратную семантику, на которую он будет опираться.

| Проба | Результат |
|---|---|
| `10_critical_state` | вложенность 0→1→1→1→0; вход при `PRIMASK=1` возвращает 1 и не снимает маску |
| `11_critical_exit` | normal/return/break/continue/outer/nested оставляют `PRIMASK=0` |
| `12_critical_irq` | база 62 такта; маска 1 мс задерживает ISR на 168 204 такта; два фронта → один pending |
| `13_critical_time` | 100 тиков без маски; 23 мс → 78, 94 мс → 7; `delay_ms(50)` = 8 400 794 такта |
| `14_critical_uart` | 1 мс: 500/500 байт, `SR=0xC0`; 200 мс: 1 байт, `SR=0xF8` (ORE) |
| `15a/15b` | BusFault/UsageFault под маской → HardFault, `HFSR.FORCED`, CFSR сохраняет класс |
| `15c` | `@trap` под маской: `R0=20`, `PRIMASK=1`, BKPT, UART работает |

Практические границы для спецификации:

- `@critical` не должна содержать OLED-кадр (23 мс на 400 кГц): это
  примерно 265 байтовых интервалов USART6 и гарантированный overrun
  без DMA/кольцевого буфера.
- `g_systick_ticks` не является монотонным временем внутри секции;
  для измерений нужен DWT, а `delay_ms` допустим, но не должен
  заменять проектную длительность.
- `HFSR.FORCED` под маской означает не «BKPT», а «конфигурируемое
  исключение эскалировано»; языковую ошибку надо определять по
  `luch_error_code`/R0, а класс — по `CFSR`.
- Компиляторные гарантии (ровно один restore, отсутствие
  double-restore/tail-call, барьеры при `-O2`, запрет callee снимать
  маску) — задача T-14, не доказанная этой C-моделью.

## Грабли, уже пойманные

- **USART6 — это F4, не F1/F7.** SR 0x00, DR 0x04, BRR 0x08, CR1
  0x0C; UE — бит 13. Старая карта давала вечное ожидание TXE.
- **OpenOCD 2 МГц нестабилен** на этом FT2232: `Invalid ACK (6)`,
  `Failed to write memory`. В конфиге 500 кГц; `connect_assert_srst`
  убран. Если flash уже стёрт и ядро в lockup, 500 кГц может не
  записать: recovery — `adapter speed 100` плюс
  `reset_config srst_only srst_nogate connect_assert_srst`, затем
  перезапуск OpenOCD без `connect_assert_srst`, чтобы отпустить SRST.
- **Одна flash-операция на холодный старт.** 30.10.2026 после
  успешной прошивки `00_identity` следующая прошивка `08_oled`
  сорвалась на стирании (`Invalid ACK (0)`, `Failed to read memory
  at 0x40023c10`) и оставила начало flash в `0xFF`. Помогла только
  передёржка питания DBG USB; после неё `00_identity` снова
  прошился и совпал по sha256. Практическое правило: не делать
  вторую flash-операцию в той же сессии питания; после прошивки
  проверять sha256/дамп и держать `00_identity` под рукой. После
  холодного старта `09_flash_info` прошился с первого раза, `verify`
  и чтение 6428 байт совпали с `image.bin`.
- **CRC и `state`:** состояние должно быть выставлено до расчёта,
  иначе `MISMATCH`.
- **`mdw` через `-c` не печатает** в этой сборке OpenOCD; используйте
  gdb `x/`.
- **Не любое «плохое» чтение — BusFault.** `0x80000000` и
  `0xFFFFFFF0` вернули 0; BusFault дал только `0x08200000` за концом
  flash.
- **`PRIMASK` меняет класс исключения.** BusFault/UsageFault под
  маской эскалируются в HardFault с `HFSR.FORCED=0x40000000`;
  `CFSR` сохраняет исходный класс. Нельзя считать `FORCED` признаком
  языковой ошибки — для этого есть `luch_error_code`/R0.
- **Длинная критическая секция теряет UART.** На 115200 один байт
  идёт 86,8 мкс; 200 мс маски дали `ORE` и оставили 1 байт из 500.
  Для длинных операций нужен DMA/кольцевой буфер, а не `@critical`.
- **Заводская прошивка** сохранена в `/tmp/opencode/sdk11m-backup/`;
  при экспериментах с flash сначала проверяйте, что загружаете, и не
  пишите option bytes.

## Что дальше

1. Сравнить F407 и F427: IRQ-таблица, 1 МБ vs 2 МБ, 128 vs 192 КБ
   SRAM, линкер и `Irq` для stdlib.
2. Решить `print`: сейчас есть `print(str)`, `print_u32`, `print_hex`;
   сигнатура в `docs/stdlib_spec.md` ещё не зафиксирована.
3. Оформить результаты в `specs/`, `adrs/`, `knowledge-base/`,
   `tasks/` и сообщить о расхождениях в `docs/` (не редактируя их).
4. Доразобрать I2C1: сверить подписи клавиш на корпусе, заменить
   или сравнить LSM9DS1 с эталонным экземпляром (X/Y насыщены),
   при необходимости повторить дрейф RTC на длинном интервале.
5. Проверить длительную стабильность OLED на 400 кГц и при
   одновременной работе с клавиатурой (20 циклов уже чисто).
6. Ethernet: KSZ8081 отвечает по MDIO, но link/autoneg не поднялись;
   проверить кабель/партнёра, затем писать MAC/DMA-драйвер.
7. T-14: проверить codegen `@critical` на сгенерированном коде —
   ровно один restore на путь, отсутствие tail-call/double-restore,
   барьеры при `-O2`, запрет callee снимать маску; отдельно —
   гарантия для non-volatile static.
8. После возврата платы прогнать [MANUAL_RUN.md](MANUAL_RUN.md):
   сборка, `00_identity`, клавиатура, RTC, IMU, `24_bus_mix` и
   проверка OLED после cold boot; перепрошивка `09` — только
   отдельным однократным шагом.
