# Контрольные эксперименты для R-DEBUG-1

Это исследовательские проверки механизмов и локальных возможностей. Они не являются реализацией компилятора «луч», final-ELF приёмкой или испытаниями STM32.

## Воспроизведение

Из корня проекта:

```powershell
python research/experiments/gdb/source_coordinates.py
python research/experiments/gdb/tool_capabilities.py
python research/experiments/gdb/clang_arm_probe.py
```

Скрипты не устанавливают зависимости. Третий требует имеющийся Clang с ARM backend; readelf добавляет проверку DIE/CFI, если доступен. Команды, exit codes и ограничения записываются в JSON рядом со скриптами; C, LLVM IR, ARM assembly, объекты и readelf dumps находятся в `artifacts/`.

## Наблюдения

| Проверка | Наблюдение | Что это подтверждает |
|---|---|---|
| Координаты | В тесте с кириллицей, emoji и CRLF `let` начинается на code-point index 18, UTF-16 index 19, UTF-8 byte 31; line=2 | Разные единицы требуют явного mapping; это Python reference model, не проверка ANTLR |
| Локальный Clang | PATH содержит Clang 22.1.7; создаёт ELF32 ARM объекты с `--target=arm-none-eabi -mcpu=cortex-m4 -mthumb` | ARM codegen доступен для C-контроля, хотя host target x86_64 |
| line | `-gdwarf-4 -gline-tables-only`: нет variable/parameter/subprogram DIE, есть line tables, `.debug_frame` и три FDE | Отсутствие subprogram DIE не равно отсутствию function symbols или stack CFI; P0 всё равно требует GDB execution |
| Обратный порядок | `-gline-tables-only -gdwarf-4`: local metadata и variable/parameter DIE присутствуют | Порядок флагов в этой сборке изменяет debug level; режим нужно проверять по артефакту |
| full | `-g -gdwarf-4`: семь variable DIE, два formal_parameter DIE, bool занимает один байт | Контрольное отображение C-скаляров возможно; семантика типов «луча» отдельно проверяется |
| Host unwind | full с `-fno-unwind-tables -fno-asynchronous-unwind-tables` сохраняет `.debug_frame`; неопределённых runtime symbols нет | На этой сборке debugger CFI отделим от runtime unwind |
| EHABI | Добавление `-funwind-tables` сохраняет host CFI и добавляет undefined `__aeabi_unwind_cpp_pr0` | Флаг может создать runtime dependency; не включать его автоматически ради GDB |
| Размещение | Все `.debug_*` в контроле имеют SHF_ALLOC=0; `.text` имеет одинаковый SHA-256 во всех шести конфигурациях | Метаданные не обязаны менять code bytes; final ELF/PT_LOAD ещё не проверены |
| GDB | Найден GDB17.2 с x86-only target; `set architecture arm` даёт `Undefined item`, хотя последующий `show architecture` оставляет общий exit code 0 | Проверка наличия GDB и exit code недостаточна для G0 |
| Остальные tools | На PATH не найдены llc, ld.lld, llvm-objcopy, llvm-dwarfdump, QEMU, OpenOCD, ARM GDB, kotlinc | Неполный PATH-аудит, а не доказательство отсутствия программ во всей системе |

Результаты: [координаты](source-coordinates-result.json), [tools](tool-capabilities-result.json), [ARM Clang](clang-arm-result.json).

Принятые исходные версии проекта отличаются от измеренных локальных. Нельзя переносить результаты Clang22 на LLVM23 без повторения, считать relocatable `.o` итоговым firmware ELF или трактовать доступный native GDB Python как поддержку ARM.
