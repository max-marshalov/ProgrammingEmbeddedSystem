# Совместимость инструментов и доказательная приёмка R-DEBUG-1

Дата: 2026-10-29. Исследование G0 и D01–D20. Связанные материалы: [реестр источников](source-registry.md), [контрольные эксперименты](../experiments/gdb/README.md), [спецификация](../../specs/2026-10-29-gdb-integration.md).

## Три независимых статуса версии

Для каждого инструмента различать `published`, `installed` и `compatible`. Наличие официального релиза отвечает только на первый вопрос. [LLVM 23.1.0](https://github.com/llvm/llvm-project/releases/tag/llvmorg-23.1.0), [GDB 18.1](https://sourceware.org/gdb/news/), [QEMU 11.1.3](https://www.qemu.org/download/) и [Kotlin 2.4.21](https://kotlinlang.org/docs/releases.html) опубликованы в первичных источниках, доступных на дату исследования. Это не подтверждение того, что именно эти сборки установлены, поддерживают выбранный target или совместимы между собой.

Для installed фиксировать полный путь executable, полный patch-level/build id и существенные configure options. Для compatible нужны наблюдаемые postconditions: LLVM читает выбранный IR/debug format; backend генерирует ARM/Thumb в нужном ABI; linker сохраняет CFI/метаданные; GDB понимает ARM, final ELF и используемые DWARF expressions; OpenOCD распознаёт конкретные probe/target; QEMU принимает конкретный boot profile. Если component не найден на PATH, статус — не найден на PATH, а не отсутствует во всей системе.

Локальный [аудит](../experiments/gdb/tool-capabilities-result.json) нашёл Clang22.1.7 и GDB17.2. Compiler host target x86_64 не помешал Clang создать ARM objects; напротив, native GDB действительно не принял ARM architecture. Он имеет Python, но это отдельная capability. Проверки по одному имени файла или версии недостаточны. Релизные страницы, справка current/master, локальная сборка и результат control fixture должны оставаться разными строками отчёта.

## Ошибка может сосуществовать с exit code 0

В сохранённом GDB batch команда `set architecture arm` выдала `Undefined item`, после чего `show architecture` успешно показала текущую i386. Общий процесс завершился с нулём. Это конкретный контрпример приёмке «команда завершилась успешно, значит ARM поддерживается». Проверять нужно итоговую architecture/capability и ошибку соответствующего запроса, а не только exit code процесса.

В MI результат команды и исполнение target также разделены: `^done`/`^running` не являются остановкой в нужном месте. Root control выше относится к CLI, но хорошо показывает общую опасность; механизм MI подтверждён отдельно [result records](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Result-Records.html) и [async records](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Async-Records.html). Runner должен проверять запрошенную capability, актуальный execution context и stop reason.

## Лестница доказательств

| Уровень | Проверяемый результат | Что остаётся недоказанным |
|---|---|---|
| Документ | Первичный контракт API/ABI/формата | Работа конкретного compiler/toolchain |
| Reference model | Арифметика coordinate mapping и граничные случаи | ANTLR/Kotlin implementation и исходные debug locations |
| C/Clang control | Возможность ARM codegen, sections/CFI/DIE на измеренной версии | Генератор «луча», final linker, GDB на target |
| Final ELF | Адреса, flags, symbols, DWARF и CFI после финальной линковки | Фактическая остановка и достоверность живых значений |
| Offline ARM GDB | Разрешение source/functions/types без подключения | Загрузка, шаги, caller context и server hooks |
| QEMU execution | Остановки/значения на выбранной модели | Реальный probe, flash, периферия и ограничения F407 |
| STM32 execution | Проверенный hardware сценарий P0/P1 | Непроверенные ISR/RTOS/optimized/P2 сценарии |

Ни один нижний уровень автоматически не наследует PASS верхнего. В частности, `llvm-dwarfdump --verify` проверяет структурные инварианты, но не знание того, каким должно быть значение переменной на исходной строке; для этого нужен независимый oracle fixture. [Документация verifier](https://llvm.org/docs/CommandGuide/llvm-dwarfdump.html) и [debug-info preservation](https://llvm.org/docs/HowToUpdateDebugInfo.html) полезны на разных уровнях и не заменяют target assertions.

## Матрица необходимых экспериментов

Все D-ID ниже относятся к будущему интегрированному компилятору. Выполненные C/reference controls не присваивают им PASS.

| Критерии | Нужное доказательство | Статус в этой работе |
|---|---|---|
| D01–D03 | Реальные address/symbol/source breakpoints и continue на точном образе | NOT TESTED |
| D04–D06 | Step/next/finish с проверкой callee/caller и source checkpoint | NOT TESTED |
| D07 | Стек из трёх ordinary functions, recursion/return paths | NOT TESTED; CFI control только поддерживает осуществимость |
| D08–D09 | Ветви/циклы и instruction stepping | NOT TESTED |
| D10 | Actual frontend: UTF-8/UTF-16/code points, CRLF, paths/remap, non-BMP | NOT TESTED; reference model PASS |
| D11–D15 | Scalar values, caller frame, RESULT=16, shadowing, location ranges | NOT TESTED; C scalar DIE control PASS |
| D16 | Attach без programming/reset с аудитом server hooks | NOT TESTED |
| D17 | Подтверждённый byte-readback нужных immutable LMA/VMA ranges совпадает с ELF; CRC-only фиксируется отдельно | NOT TESTED |
| D18 | Final ELF/BIN, PT_LOAD, linker retention и runtime dependencies | NOT TESTED; ARM objects имеют non-alloc debug sections |
| D19–D20 | Negative scenarios, bounded waits, logs и cleanup только своих процессов | NOT TESTED; локальная ошибка architecture зафиксирована |

Для D10 сравнивать извлечённые реальные spans и ожидаемые raw byte ranges, а не два вызова одной и той же функции SourceManager. Для D11–D15 manifest ожиданий задаёт математически известные значения и declaration identity. При остановке перед присваиванием проверяется старое состояние; после реального шага — новое. Проверка глобального x вместо локального x должна специально проваливаться. Семантика initializer при same-block shadowing берётся из подтверждённого semantic contract языка, а не назначается DWARF emitter.

## Что именно подтверждено локально

[Clang control](../experiments/gdb/clang-arm-result.json) содержит шесть ARM object-конфигураций. В измеренной сборке расположение `-gdwarf-4` после `-gline-tables-only` включало полный debug mode; обратный порядок оставлял line-only metadata. Это причина проверять emitter/artifact, а не превращать порядок в универсальный рецепт для любого инструмента. Stable O0 `.text` оказался одинаковым во всех конфигурациях; это наблюдение о данном C control, не требование побайтового равенства разных debug/release профилей.

В full контроле readelf обнаружил семь variable DIE, два formal-parameter DIE и byte-size=1 у `_Bool`. Line-only не имел этих variable/parameter DIE, но содержал три FDE `.debug_frame` и таблицу строк. Из этого нельзя заключить, что line-only неспособен показать function name: symbol table — отдельный источник имён. Проверка P0 остаётся поведенческой. [Clang debug modes](https://clang.llvm.org/docs/UsersManual.html#controlling-debug-information).

## Минимальный формат будущего отчёта

Для каждой строки: spec revision, D-ID, target/profile, tool paths/versions, source/build/ELF/BIN identity, команды argv, expected/actual, stop reason, PC/function/source, selected frame, stdout/stderr и итог `PASS|FAIL|NOT TESTED`. Отдельно записать `reference-model-only`, `clang-control-only`, `final-ELF`, `offline-GDB`, `QEMU` или `STM32`. Если отсутствуют compiler/board, результат не переписывается в «условный PASS».

Не добавлять отдельную runtime-зависимость ради отчётности. Использовать существующий test framework; если его нет, сначала небольшой runner с deadline и fixture assertions. На JVM I/O-потоки нужно вычитывать, а жизненным циклом процессов управлять явно: [Process](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/Process.html), [ProcessHandle](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/ProcessHandle.html). Для Python аналогичные обязанности определяются [subprocess](https://docs.python.org/3/library/subprocess.html). Эти API не означают автоматическую очистку произвольного дерева процессов на любой ОС.

## Решение

G0 следует принять только после проверки наблюдаемых capabilities и нахождения реального compiler/build. После этого реализовывать P0 и P1 последовательно на закреплённом toolchain. Исследование достаточно для выбора архитектуры и экспериментов; оно не может заменить отсутствующий ARM GDB, compiler, QEMU или доступ к стенду.
