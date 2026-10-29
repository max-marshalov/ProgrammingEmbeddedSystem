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
| BKPT без отладчика | HardFault с `HFSR.DEBUGEVT=0x80000000`, код 20 (см. HW11) |
| Невалидный адрес | не любое чтение даёт BusFault; см. HW12 |

Подробности и статусы — в [`HYPOTHESES.md`](HYPOTHESES.md). Снимок
заводской прошивки (2 МБ) лежит вне репозитория:
`/tmp/opencode/sdk11m-backup/factory-sdk11m.bin`, sha256
`847828ff99d899072a8c0e66bd7b53152edb39003f6ea6a0be0590fb9b60fbc5`.
Заводскую прошивку разрешено заменять; option bytes не трогать.

## Состав

```
include/            регистры и API (board.h, clock.h, uart6.h, trace.h, faults.h)
src/                startup, clock, uart6, delay, trace, faults, print
src/probes/         00_identity, 01_clock_ab, 02_trap, 03_badaddr,
                    04_unaligned, 05_irq_sw, 06_button
ld/                 flash427.ld (2 МБ flash), ram427.ld (всё в RAM)
openocd/            sdk11m-f427.cfg — самостоятельная копия настроек
host/               capture.py, decode_trace.py, run_ram.sh, run_ram.gdb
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
`ERROR=6`, `LED=7`, `DONE=8`, `IRQ=9`.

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

## Грабли, уже пойманные

- **USART6 — это F4, не F1/F7.** SR 0x00, DR 0x04, BRR 0x08, CR1
  0x0C; UE — бит 13. Старая карта давала вечное ожидание TXE.
- **OpenOCD 2 МГц нестабилен** на этом FT2232: `Invalid ACK (6)`,
  `Failed to write memory`. В конфиге 500 кГц; `connect_assert_srst`
  убран. Если flash уже стёрт и ядро в lockup, 500 кГц может не
  записать: recovery — `adapter speed 100` плюс
  `reset_config srst_only srst_nogate connect_assert_srst`, затем
  перезапуск OpenOCD без `connect_assert_srst`, чтобы отпустить SRST.
- **CRC и `state`:** состояние должно быть выставлено до расчёта,
  иначе `MISMATCH`.
- **`mdw` через `-c` не печатает** в этой сборке OpenOCD; используйте
  gdb `x/`.
- **Не любое «плохое» чтение — BusFault.** `0x80000000` и
  `0xFFFFFFF0` вернули 0; BusFault дал только `0x08200000` за концом
  flash.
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
