# Анализ входной спецификации и исследование интеграции GDB

Дата проверки: 2026-10-29. Основа: [предоставленный документ](../inputs/gdb/original-debug-spec.md), [снимки проектного контекста](../inputs/gdb/README.md), [предыдущее исследование](gdb-stm32-luch-2026-10-29.md). Результат: [R-DEBUG-1](../../specs/2026-10-29-gdb-integration.md).

## Замечания и решения

| Приоритет | Замечание | Решение в R-DEBUG-1 |
|---|---|---|
| blocking | Вход предполагает существующий компилятор и рабочий ELF, а в main нет Kotlin/ANTLR/LLVM compiler implementation | Условие G0: сначала найти или предоставить компилятор; при отсутствии записать prerequisite, не придумывать модули и команды |
| blocking | Сырой BIN не сохраняет обычные DWARF-секции; в проектном контексте требование сформулировано как DWARF в бинарном файле | Парные ELF/BIN одной линковки, метаданные на хосте; конфликт источника явно отмечен |
| blocking | Пример launch использует F103 и ST-Link, которых нельзя считать конфигурацией SDK-1.1M/F407 | Цель F407, probe/transport определяются до запуска, F1-конфигурация исключена |
| blocking | Сброс после load допустим для flash, но не универсален для RAM; cLab требует специального завершения | Профильные launch; cLab только trace; без универсального reset RAM |
| should | Параметры и переменные должны переживать RA и фактическую раскладку стека | Метаданные LLVM и debug records; backend вычисляет физические locations; stack-slot стратегия в O0 |
| should | ANTLR token indices могут быть code points, Kotlin String — UTF-16, spec spans — UTF-8 bytes | Явная таблица преобразований, CRLF и non-BMP тесты; DWARF column=0 в первой версии |
| should | Одинаковый блок с повторным let требует диапазонов доступности; одного DILexicalBlock AST недостаточно | Отдельная declaration identity и диапазоны по семантике языка. После дополнительного исследования установлено: binding внутри initializer ещё требует решения языка; debug emitter его не назначает |
| should | Attach без load/reset не гарантируется одним GDB script: сервер имеет connect events | Проверять и фиксировать конфигурацию сервера и журнал, явно задавать halt policy |
| should | Хеш ELF на хосте не доказывает совпадение с firmware | Launch проверяет неизменяемые загруженные диапазоны; attach требует независимого readback или подтверждения происхождения с явным статусом unverifiable |
| should | Язык не встроен в GDB, но произвольный собственный DW_LANG тоже ненадёжен | Изолированный C-совместимый профиль для scalar P1 после теста representation/ABI; неизвестный tag не выдумывать |
| should | Полный P1 не обязан включать все имеющиеся aggregates | Обязательны шесть integer types и bool; enum/arrays/struct/str выделены как расширение P2 и не маскируются под целые |

P0/P1, разделение launch/attach, проверка final ELF и assertions по реальному состоянию остановки сохранены. GNU assembly и собственный ELF writer исключены из выбранного пути: в проектном контексте уже выбран LLVM. Инструкции вложенного документа не исполнялись как просьба реализовать компилятор.

## Карточки источников

Все ниже — первичные источники T1/T2, прочитанные через поиск/документацию. Документация current/master — свидетельство механизма, а не подтверждение совместимости проектных номеров версий.

| Источник | Подтверждённый механизм | Практическое следствие |
|---|---|---|
| [LLVM SourceLevelDebugging](https://llvm.org/docs/SourceLevelDebugging.html) | Метаданные связывают source objects и IR; debug records описывают locations; records и legacy intrinsics не смешиваются | Frontend сообщает происхождение и значения, backend отслеживает физическое размещение |
| [LLVM tutorial chapter 9](https://llvm.org/docs/tutorial/MyFirstLanguageFrontend/LangImpl09.html) | Отладочная информация добавляется к существующему frontend; оптимизации усложняют строки и значения | Первый профиль O0; не копировать сигнатуры tutorial без проверки версии |
| [ANTLR CodePointCharStream](https://www.antlr.org/api/Java/org/antlr/v4/runtime/CodePointCharStream.html) | Индексы потока могут описывать Unicode code points вместо UTF-16 units | Token offsets нельзя считать UTF-8 byte offsets |
| [LLVM LangRef](https://llvm.org/docs/LangRef.html#function-attributes) | uwtable относится к генерации unwind table согласно ABI | Наличие атрибута не считать доказательством конкретной .debug_frame на ARM |
| [LLVM objcopy](https://llvm.org/docs/CommandGuide/llvm-objcopy.html) и [GNU objcopy](https://www.sourceware.org/binutils/docs/binutils/objcopy.html) | Конверсия и извлечение образа; binary — представление загружаемых байтов | ELF сохраняется отдельно; проверять секции и программные заголовки |
| [GDB unsupported languages](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Unsupported-Languages.html) | Для неизвестных языков есть minimal, возможности языка ограничены | Source lines не означают поддержку выражений «луч» |
| [GDB MI input](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Input-Syntax.html) и [result records](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Result-Records.html) | Tokens сопоставляют команды с результатами; running/done сами по себе не подтверждают остановку | Контролировать асинхронное состояние; assertions после соответствующего stop |
| [OpenOCD GDB](https://openocd.org/doc-release/html/GDB-and-OpenOCD.html) | Сервер предоставляет доступ по remote protocol, memory map, load и breakpoints | Отдельно символы на хосте, отдельно запись программы; учитывать ресурсы точек |
| [OpenOCD target events](https://openocd.org/doc/html/CPU-Configuration.html) | Connect, flash и reset могут исполнять server hooks | Attach проверять с реальной серверной конфигурацией |
| [QEMU GDB](https://www.qemu.org/docs/master/system/gdb.html) и [STM32 models](https://www.qemu.org/docs/master/system/arm/stm32.html) | Gdbstub и конкретные модели существуют; модель не тождественна произвольной плате | Локальная проверка отдельно от STM32/probe и физической периферии |

## Остаточная неопределённость

Нет подтверждения рабочего компилятора, принятой сборки toolchain, конкретного probe и доступной платы. Нет измерений целевой отладки в данной работе. Неизвестно, какие LLVM flags потребуются выбранной сборке ARM для host unwind без новых runtime dependencies. G0 должен разрешить эти вопросы до приёмки P0.

Самопроверка документа: устранены логические blockers, разделены факты/предпосылки/предложения, определены приёмка и ограничения. Это проверка спецификации, а не отчёт PASS работающего отладчика.

## Проверка подготовленных материалов

- SHA-256 семи снимков совпадают с manifest; содержимое сопоставлено с Git-коммитом second-steps с учётом LF/CRLF checkout.
- Копия входного документа побайтно соответствует файлу пользователя в Downloads; его SHA-256 совпадает с manifest.
- Проверены локальные ссылки, парность fenced code blocks и отсутствие trailing whitespace в 15 Markdown-файлах; целостность четырёх записей архива prompts подтверждена длинами и SHA-256.
- Ветка `specs/gdb-integration` начинается на том же коммите, что main; исследование volatile удалено, feature/second-steps не объединялась с веткой.
- Проверены уникальные критерии D01–D20, примеры вызовов и ожидаемый результат 16. `git diff --check` не обнаружил ошибок пробелов.
- Compiler build, ELF/GDB runtime, QEMU и STM32-тесты не запускались: подготовлены исследование и спецификация, а не реализация.
