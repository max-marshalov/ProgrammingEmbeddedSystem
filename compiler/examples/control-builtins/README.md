# Программы для control-builtins

`masks` проверяет вложенные save/restore; `critical-exits` — маску и выходы из
вложенных секций; `pending` — отложенный SysTick; `barriers` — работу с SRAM.
`trap`, `unreachable` и их варианты `*-critical` ожидают коды 20 и 21. Проверка
предусловий использует отдельную ошибку 1.

После сборки JAR из `compiler/`:

```sh
LUCH_LLVM_BIN=/usr/lib/llvm-23/bin LUCH_QEMU=/usr/bin/qemu-system-arm \
  python3 tools/qemu_examples.py --controls-only
```

Запуск проверяет состояние и код на QEMU `netduinoplus2`. Внешние устройства,
DMA и работа физической платы им не проверяются.

Поимённые результаты: [RESULTS.md](RESULTS.md). Программы также запускаются
параметризованным `ControlExamplesTest` при `mvnw verify` с заданными LLVM/QEMU.
