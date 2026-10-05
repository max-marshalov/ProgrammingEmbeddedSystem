# Тулчейн

## 1 Состав

| Инструмент | Версия | Назначение |
|---|---|---|
| `llc` | 23.1 | сборка `.ll` в `.o` вместе с DWARF |
| `clang` | 23.1 | альтернатива для сборки `.ll` в `.o`; сборка рантайма на C |
| `ld.lld` | 23.1 | линковка `.o` в `.elf` |
| `llvm-objcopy` | 23.1 | `.elf` в `.bin` |
| `llvm-dwarfdump` | 23.1 | чтение DWARF |
| `qemu-system-arm` | 11.1 | локальный прогон образа, машина `netduinoplus2` |
| `openocd` | 0.12 | отладка на физическом стенде |
| `gdb` | 18.1 | отладочный клиент |
| `kotlinc` | 2.4 | компилятор проекта |

## 2 Конвейер сборки

```
исходник
  компилятор
  .ll
  llc -O0 -mtriple=thumbv7em-none-eabihf -mcpu=cortex-m4 -filetype=obj
  .o
  ld.lld -T <скрипт линковки профиля>
  .elf
  llvm-objcopy -O binary
  .bin
```
