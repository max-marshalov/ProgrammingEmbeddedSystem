# Context

## Task

Портировать Doom на Luch для SDK-1.1M, минимум два полноценных уровня. Платы
нет: разработка и проверка — в QEMU. Текущий шаг: собрать и записать ключевые
данные по целевой плате и QEMU-профилю, затем короткий отчёт.

## Repo Facts

- Целевая модификация — `Type 427`, STM32F427VIT6: 2 МиБ flash, 192 КиБ SRAM,
  64 КиБ CCM, измерено 168 МГц.
- Дисплей: WEO012864D / SSD1306, 128×64, 1 бит, I2C1 `0x3C`; полный кадр
  94 мс на 100 кГц и 23 мс на 400 кГц.
- Рабочий образец драйверов — примеры SDK (display, bus, keypad).
- QEMU-профиль: `netduinoplus2`, STM32F405, 128 КиБ SRAM, 1 МиБ flash,
  64 КиБ CCM; `qemu.ld` ограничивает образ 126 КиБ.
- `compiler/dist` и `compiler/target` отсутствуют: компилятор нужно собрать.
  LLVM 23.1.5, QEMU 11.1.3, JDK 25 установлены.

## Constraints

- `docs/` не изменять.
- Нет платы: OLED, I2C и клавиатура в QEMU не моделируются.
- В Luch нет сырых указателей, динамической памяти и указателей на функции.

## Active Decisions

- Данные по плате и QEMU записаны в
  `knowledge-base/doom-port-target-baseline.md`.
- Для QEMU проверять кадр через дамп RAM/QMP; ресурсы уровней — отдельно от
  SRAM-образа (модель flash или CCM), это ещё не реализовано.

## Relevant Paths

- `knowledge-base/doom-port-target-baseline.md`
- `knowledge-base/sdk11m-f427-stand.md`
- `compiler/runtime/qemu.ld`
- `compiler/runtime/tests/qemu_probe.py`
- `docs/hardware.md`
