# Ручной прогон восстановленного дерева

Плановая процедура на будущее: проверить на реальной SDK-1.1M, что
восстановленный код ведёт себя как до потери рабочего дерева, и что
flash-образ `09_flash_info` и периферия не деградировали.

Прогон ручной: часть шагов требует нажать клавиши, наклонить плату и
посмотреть на OLED. Автоматическая часть — сборка, загрузка RAM-образов,
UART-захват и разбор CCM-трассы.

## Когда выполнять

- Плата снова доступна, DBG USB подключён.
- Текущая ветка содержит восстановленное дерево (`55b1b17` или later).
- `docs/` не трогать; все результаты складывать в `tmp/manual-run/`.
- Если нужен именно восстановленный `09_flash_info` 6436 байт, а не
  старый 6428-байтовый образ на плате, сначала прочитать раздел
  «Осторожно: перепрошивка».

## Предусловия

```bash
cd experiments/sdk11m-probe
```

- `openocd` не запущен, порты `3333/4444` свободны.
- UART — `/dev/serial/by-id/usb-LMT_Ltd._SDK_1.1M_Debugger-if01-port0`
  (`ttyUSB1`).
- Питание платы можно передёрнуть через DBG USB.
- Известный хороший образ: `build/flash427-pll168-09_flash_info/image.bin`.
- Аварийный образ: `build/flash427-pll168-00_identity/image.bin`.
- Заводской дамп: `/tmp/opencode/sdk11m-backup/factory-sdk11m.bin`,
  sha256 `847828ff99d899072a8c0e66bd7b53152edb39003f6ea6a0be0590fb9b60fbc5`.

## 0. Сборка и фиксация состояния

```bash
for p in 00_identity 01_clock_ab 02_trap 03_badaddr 04_unaligned \
         05_irq_sw 06_button 07_i2c_scan 08_oled 09_flash_info \
         10_critical_state 11_critical_exit 12_critical_irq \
         13_critical_time 14_critical_uart 15a_critical_bus \
         15b_critical_unaligned 15c_critical_trap 16_i2c_map \
         17_keypad 18_rtc 19_rtc_drift 20_imu_id 21_imu_stream \
         22_imu_regs 23_imu_fs 24_bus_mix 25_rtc_misc 26_imu_orient; do
  make -s PROFILE=ram427 CLOCK=pll168 PROBE="$p" -j4
done
make -s PROFILE=flash427 CLOCK=pll168 PROBE=09_flash_info -j4
```

Записать в `tmp/manual-run/$(date +%Y%m%dT%H%M%S)/build.txt`:

```bash
git rev-parse HEAD
llvm-size build/flash427-pll168-09_flash_info/image.elf
sha256sum build/flash427-pll168-09_flash_info/image.bin
```

Ожидание: все команды завершаются успешно, `09_flash_info` даёт
`text=6436`, `bss=4640`.

## 1. Холодная загрузка и текущий flash-образ

1. Передёрнуть DBG USB.
2. Посмотреть на OLED.
3. Снять UART-лог на 5–10 секунд.

Ожидание:

- OLED показывает `LUCH FLASH`, `F427 168 MHZ`, `FLASH PROFILE`,
  `RESET ...`.
- UART: `FLASH_INFO ready hz=168000000 apb1=42000000`.
- Нет повторяющихся `BOOT` (нет boot-loop).

Это проверяет образ, который уже лежит во flash. Если на плате старый
6428-байтовый образ, это нормально; восстановленный исходник собирается
в 6436 байт.

## 2. Идентичность и память: `00_identity`

```bash
host/run_ram.sh build/ram427-pll168-00_identity/image.elf
```

Ожидание:

- `DEV_ID=0x419`, `REV_ID=0x2001`;
- flash 2048 KiB;
- UID `003b00293039510a38303439`;
- SRAM1/2/3 и CCM читаются и пишутся;
- трасса заканчивается `DONE`, CRC OK.

## 3. Клавиатура: `17_keypad`

```bash
CAPTURE_SECONDS=25 host/run_ram.sh build/ram427-pll168-17_keypad/image.elf
```

Сначала нажать **верхнюю левую** клавишу — проба начнёт 20-секундное
окно. Затем:

1. Нажать все 12 клавиш по порядку сверху вниз.
2. Удержать `id0` 2–3 секунды.
3. Тройки:
   - одна строка: `0+1+2`;
   - один столбец: `0+3+9`;
   - разные строки: `0+4+8`, `2+6+9`, `3+7+11`.

Ожидание:

- все id `0..11` по одному разу, каждое нажатие даёт `down` и `up`;
- удержание `id0` даёт одно длинное событие;
- для проверенных троек маска равна сумме id, без фантомных битов:
  `0+4+8=0x111`, `2+6+9=0x244`, `3+7+11=0x888`.

## 4. RTC: alarm, SRAM, EEPROM — `25_rtc_misc`

```bash
host/run_ram.sh build/ram427-pll168-25_rtc_misc/image.elf
```

Ожидание:

- alarm 0 срабатывает примерно через 5 секунд: `fired=1`;
- 64 байта SRAM: `mismatches=0`, `restore_mismatches=0`;
- EEPROM `0x57`, 8 байт с `0x00`: запись/чтение/восстановление без
  ошибок; EUI `0xF0..0xF7` не трогается;
- трасса CRC OK.

## 5. Дрейф RTC: `19_rtc_drift`

```bash
CAPTURE_SECONDS=140 host/run_ram.sh build/ram427-pll168-19_rtc_drift/image.elf
```

Затем:

```bash
host/rtc_drift.py <лог>
```

Ожидание:

- 120 валидных интервалов;
- оценка порядка `+205 ppm` (ранее `+17.73 s/day`, standard error
  `110 ppm`);
- нет NACK/timeout.

Значение не обязано совпасть до ppm: важны 120 интервалов и отсутствие
сбоев. Это не лабораторное измерение; для точного числа нужен длинный
интервал.

## 6. IMU: `21_imu_stream`

```bash
host/run_ram.sh build/ram427-pll168-21_imu_stream/image.elf
```

Во время прогона наклонять плату в руках в разные стороны.

Ожидание (известный дефект):

- X/Y остаются на `+32764/-32764` (полная шкала ±2 g);
- Z, gyro и mag реагируют на наклон;
- это подтверждает T-16, а не ошибку шины или конфигурации.

Опционально:

```bash
host/run_ram.sh build/ram427-pll168-23_imu_fs/image.elf
host/run_ram.sh build/ram427-pll168-26_imu_orient/image.elf
```

`26_imu_orient` требует положить плату в шесть ориентаций; если сенсор
исправен, вектор должен следовать гравитации.

## 7. Смешанная нагрузка: `24_bus_mix`

```bash
host/run_ram.sh build/ram427-pll168-24_bus_mix/image.elf
```

Ожидание:

- 20 полных кадров OLED на 100 кГц + сканы клавиатуры;
- `errors=0`;
- около 333 млн циклов (~2 с).

## 8. Опционально: `@critical` smoke

Если нужен полный regression:

```bash
host/run_ram.sh build/ram427-pll168-10_critical_state/image.elf
host/run_ram.sh build/ram427-pll168-11_critical_exit/image.elf
host/run_ram.sh build/ram427-pll168-12_critical_irq/image.elf
host/run_ram_uart.sh build/ram427-pll168-14_critical_uart/image.elf
```

Ожидание:

- `10`: `before=0 ... exit1=0`, вложенность и `MASKED` корректны;
- `11`: все выходы `=0`, ровно один restore на путь;
- `12`: базовый `count=1`, `latency=62`; под маской `count=0`,
  после выхода `count=1`;
- `14`: `short count=500`, `long count=1` и `ORE` в статусе.

## 9. Осторожно: перепрошивка `09_flash_info`

Делать только если нужно проверить именно восстановленный 6436-байтовый
образ. На этом стенде **одна flash-операция на холодную загрузку**:
вторая подряд может оставить контроллер в состоянии, где erase/program
падает с `Invalid ACK`.

Порядок:

1. Убедиться, что OpenOCD остановлен.
2. Передёрнуть DBG USB.
3. Один раз выполнить:

```bash
openocd -f openocd/sdk11m-f427.cfg \
  -c "program build/flash427-pll168-09_flash_info/image.bin 0x08000000 verify reset exit"
```

4. Проверить readback:

```bash
openocd -f openocd/sdk11m-f427.cfg \
  -c "init; dump_image /tmp/sdk11m-09-readback.bin 0x08000000 6436; shutdown"
sha256sum /tmp/sdk11m-09-readback.bin build/flash427-pll168-09_flash_info/image.bin
```

Хеши должны совпасть. Если program/erase упал:

- не повторять в этой же сессии;
- передёрнуть DBG USB;
- восстановить `00_identity` тем же однократным способом;
- если flash читается как `FF`, сначала cold boot, потом один program.

Option bytes не писать.

## 10. Завершение

1. Остановить OpenOCD и фоновые захваты.
2. Передёрнуть DBG USB.
3. Убедиться, что OLED снова показывает `09_flash_info`, а UART — `ready`.
4. Сложить логи в `tmp/manual-run/<timestamp>/`.
5. Заполнить итоговую таблицу ниже и, если появились новые факты,
   обновить `HYPOTHESES.md`, `README.md` и KB-карточку.

## Критерии прохождения

| Шаг | Критерий |
|---|---|
| Сборка | все 29 RAM-пробников и `09_flash_info` собираются; `09` = 6436 B |
| Старт | OLED показывает `09_flash_info`; UART `ready`; нет boot-loop |
| `00_identity` | `DEV_ID=0x419`, flash 2048 KiB, UID совпадает, память OK |
| `17_keypad` | 12 клавиш, hold, тройки без фантомов |
| `25_rtc_misc` | alarm `fired=1`, SRAM/EEPROM без mismatches |
| `19_rtc_drift` | 120 валидных интервалов, оценка порядка +205 ppm |
| `21_imu_stream` | ожидаемое насыщение X/Y; Z/gyro/mag реагируют |
| `24_bus_mix` | 0 ошибок |
| Финал | после power cycle OLED и UART снова в норме |

## Результаты

Заполнить после прогона:

- Дата/время:
- Commit:
- Версия OpenOCD:
- Прошивка: старый 6428 B / новый 6436 B / не перепрошивалась
- `00_identity`:
- `17_keypad`:
- `25_rtc_misc`:
- `19_rtc_drift`:
- `21_imu_stream`:
- `24_bus_mix`:
- Итог: pass / fail / pass с замечаниями
- Ссылки на логи:
