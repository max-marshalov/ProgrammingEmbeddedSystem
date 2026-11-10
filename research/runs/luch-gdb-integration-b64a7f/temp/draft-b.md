# Интеграция GDB: какие упрощения выдерживают проверку

Для R-DEBUG-1 рекомендую ограниченную интеграцию через LLVM/DWARF, сначала для обычных функций и скаляров при O0. Основной риск — получить убедительную картинку с неверными значениями: правильное имя файла ещё не связывает исполняемые байты, текущий кадр и исходную декларацию. Поэтому архитектура должна проверять эту цепочку по частям. Материал подготовлен по исследованиям 2026-10-29 и уточнениям 2026-11-10; старые измерения не выдаются за повторные испытания.

## 1. Готовность проекта и совместимость инструментов

На исследованном состоянии main реальный компилятор «луча» не найден. SourceManager, debug emitter и test runner здесь обозначают предлагаемые обязанности, а не существующие классы. Обнаруженный на PATH GDB17.2 не принял `set architecture arm`; Clang22.1.7 создал ARM objects. Эти разные результаты показывают, почему host architecture и наличие executable не заменяют проверку capability. Сохранённые команды и JSON находятся в [контрольных опытах](../../../experiments/gdb/README.md). Требование ARM-совместимой сборки GDB прямо соответствует модели OpenOCD. [75](https://openocd.org/doc/html/GDB-and-OpenOCD.html)

Сильнейшее возражение против осторожного G0 таково: LLVM и GDB давно поддерживают ARM, значит интеграция должна быть в основном механической. Для выбора общей архитектуры это хороший довод. Для утверждения конкретной совместимости — недостаточный: заголовок LLVM23 содержит нужные функции вставки records, но не подтверждает их наличие в выбранном Kotlin binding. Аналогично доступный GDB может не знать ARM вообще. Минимальный пробный модуль и capability-команды стоят дешевле исправления ложной полной поддержки. [27](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/include/llvm-c/DebugInfo.h)

Нужно различать три статуса: версия опубликована, executable установлен, нужный сценарий работает. В отчёте фиксируются путь, полная версия, существенные настройки сборки и фактические постусловия. Current LLVM doxygen может относиться к следующей линии разработки; его типы полезны для навигации, но источник истины для выбранного textual IR — принятый parser и закреплённая документация. Проверка структуры DWARF становится следующим уровнем, а не заменой первого. [38](https://llvm.org/docs/CommandGuide/llvm-dwarfdump.html)

Исторический Clang-контроль показал ещё один конкретный обход слабых проверок: порядок `-gdwarf-4` и `-gline-tables-only` менял фактический debug level. В одном порядке не было variable/parameter DIE, в обратном они присутствовали. Это измерение одной версии C compiler, не универсальный рецепт для LLVM23. В G0 следует проверять emitted metadata и итоговый артефакт, а не присутствие ожидаемых слов в argv. [Контроль и шесть конфигураций](../../../experiments/gdb/README.md).

Другой слабый критерий — общий exit code. В сохранённом GDB batch ошибка выбора ARM сосуществовала с exit0 после успешной следующей команды. Поэтому runner должен проверять ответ каждой обязательной операции и состояние после неё. Для будущей MI интеграции разделение command result и асинхронного исполнения уже задано самим протоколом. [64](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Output-Syntax.html)

Выбранный путь не требует нового firmware runtime ради отладки. Главные данные остаются в ELF на хосте; probe/server предоставляет регистры, память и управление выполнением. Но окончательный набор firmware sections и зависимостей проверяется после линковки: успешный объект C не является конечным ELF «луча». Раздельные решения о debugger CFI и runtime exception data видны в точном LLVM23 source. [26](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/lib/CodeGen/AsmPrinter/ARMException.cpp)

## 2. Координаты, пути и происхождение кода

Корректный DWARF начинается раньше backend: со стабильной связи инструкции и исходных байтов. ANTLR CodePointCharStream считает Unicode code points, Kotlin Char — UTF-16 units. После символа вне BMP эти индексы расходятся, а UTF-8 byte offset отличается от обоих. Поэтому копирование token index в byte-based SourceSpan неверно по контракту используемых представлений. [53](https://www.antlr.org/api/Java/org/antlr/v4/runtime/CodePointCharStream.html)

Возражение «в языке только ASCII identifiers» не устраняет проблему. До идентификатора могут находиться кириллический комментарий, строка или emoji; token остаётся ASCII, но его начало уже сдвинуто. Reference model действительно дал для `let` code-point index18, UTF-16 index19 и byte offset31. Это проверка арифметики, не выполнение реального frontend; отдельный ANTLR/Kotlin fixture необходим. [56](https://kotlinlang.org/docs/characters.html)

Token stop включителен, а optional indices могут быть отрицательными. Следовательно, полуоткрытый span должен строиться через явный перевод границ и отдельное правило для EOF/synthetic tokens. Нельзя безусловно прибавлять единицу к отсутствующему stop или превращать синтетический узел в якобы существующий символ. SourceManager должен сохранять исходные bytes, таблицу строк и проверяемую политику CRLF. [54](https://www.antlr.org/api/Java/org/antlr/v4/runtime/Token.html)

После lowering сохраняется не только строка, но и происхождение узла: пользовательский, производный от исходного выражения либо искусственный. У LLVM есть правила сохранения, объединения, переназначения и удаления debug locations. Когда единственного честного source origin нет, удаление location предпочтительнее выдуманного совпадения. Иначе generated startup или вспомогательный store могут получить пользовательскую строку и нарушить stepping. [36](https://llvm.org/docs/HowToUpdateDebugInfo.html)

Наличие line table также не определяет удобный source step. Разные инструкции могут относиться к одной строке, а одна конструкция — занимать несколько диапазонов. LLVM Key Instructions отдельно решает часть вопросов выбора остановок через source atoms и ранги; это возможное последующее улучшение, требующее поддержки frontend/backend. Начальный O0 обязан иметь понятные checkpoints без обещания полного отсутствия повторных остановок. [39](https://llvm.org/docs/KeyInstructionsDebugInfo.html)

Полные логические пути нужны для различения одноимённых файлов. GDB source directories и substitute-path помогают найти перенесённый текст, однако совпавший путь не подтверждает совпавшие bytes. Поэтому manifest связывает исходники с ELF через содержимое, а remap меняет способ поиска. D10 должен проверять одинаковые basename в разных каталогах, пробелы, Unicode path и перенос дерева с намеренно изменённым файлом. [58](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Source-Path.html)

## 3. LLVM, DWARF и значения переменных

В минимальной модели emitter создаёт compilation unit, files, subprograms, lexical blocks, исходные types, variable descriptors и instruction locations. LLVM metadata различает эти роли; `DILocation.scope` связывает инструкцию с допустимой областью. Лучше иметь один источник координат и одну семантическую идентичность, чем параллельно восстанавливать их из строки имени при генерации DWARF. [33](https://llvm.org/docs/LangRef.html)

Стабильные O0 stack slots — оправданное упрощение первой версии: declare record описывает адрес объекта, value record — само значение. Но slot решает размещение, а не видимость и не binding. Точная LLVM23 документация подтверждает минимальный declare/value путь и запрещает смешивание новых records с legacy debug intrinsics в одном module. Textual emitter должен проверить именно этот формат фактическим parser. [28](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/docs/SourceLevelDebugging.md)

Самое сильное возражение здесь — сразу применить assignment tracking, поскольку оно современнее и умеет связывать source assignments со stores. Это полезное направление для сложных трансформаций, но не обязательная предпосылка ограниченного O0. Оно требует DIAssignID и соответствующего pipeline; произвольный запуск opt не подразумевает включение нужного прохода. Кроме того, текущие примеры сериализации расходились, что усиливает необходимость pinned parser probe. [35](https://llvm.org/docs/AssignmentTracking.html)

Определять окончательный аппаратный регистр во frontend нельзя. Register allocation, spill/reload и перемещения меняют физическое положение значения. LLVM instruction referencing иллюстрирует отслеживание определяющих machine operands; потерянное значение должно стать недоступным, а не остаться привязанным к перезаписанному регистру. Конкретную включённость механизма на выбранном ARM target ещё надо проверить. [40](https://llvm.org/docs/InstrRefDebugInfo.html)

P1 должен охватывать i8/i16/i32, u8/u16/u32 и bool с исходным размером и signedness. Memory representation проверяется отдельно от SSA: возможный i1 не означает однобитный объект памяти. Параметр, local и static требуют правильных descriptor/location, а не общего числового псевдонима. Локальный C-контроль увидел byte-sized `_Bool`, но layout «луча» остаётся отдельным условием. [33](https://llvm.org/docs/LangRef.html)

Повторный let создаёт отдельную declaration identity. В языке разрешено затенение, но сохранённый текст не выбирает однозначно binding x внутри `let x: i32 = x + 1;`. Нельзя назначить ответ через DWARF. Базовый fixture использует разные константные initializer; различающий self-name test появляется после утверждения semantic contract. DWARF start_scope и lexical ranges позволяют описывать уже принятое правило, а не принимать его. [42](https://dwarfstd.org/doc/DWARF4.pdf)

Практичное предложение пометить unit как DW_LANG_C99 заслуживает сохранения: поддержанный C parser даёт полезные scalar expressions без разработки нового GDB frontend. Но это кандидат ограниченного compatibility profile. GDB не перечисляет «луч» среди поддержанных языков, а fallback minimal имеет ограниченные возможности. Ни C99 tag, ни расширение `.luch` не добавляют saturating operators, `as` или `@builtins`. [59](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Unsupported-Languages.html)

Есть конкретный контрпример обещанию «простые исходные имена работают»: `auto` и `long` допустимы по сохранённому списку keywords «луча», но конфликтуют с C parser. Нужно проверить quoting, qualification или symbol API для local/global/function и документировать рабочую форму. Совпавший global не должен удовлетворять assertion о local; рядом со значением проверяются type, symbol и scope. Переименование fixture скрывает дефект. [62](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Symbols.html)

Working language также требует наблюдаемой проверки. Ручная установка отключает автоматическую смену языка; в auto GDB обычно следует данным текущего frame, но неизвестный контекст способен сохранить прежний выбор. Поэтому тест смотрит `show language` и actual source/frame, а не считает parser известным из suffix. Это небольшой дополнительный gate, необходимый для достоверности P1. [63](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Automatically.html)

## 4. Стек ARM и границы поддержки

Для обычных вызовов нужно восстановить caller SP, return address и сохранённые регистры в фактическом диапазоне PC. AADWARF32 редакции2025Q4, issue2026-01-23, требует `.debug_frame` от применимых producers и задаёт CFA через call-site SP caller. Поэтому для выбранного Arm32 профиля host CFI является контрактом, а не необязательным украшением line tables. [23](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/aadwarf32/aadwarf32.rst)

Сильнейший довод за повторное использование `.ARM.exidx` — таблица уже присутствует и тоже связана с раскруткой. Он не выдерживает перехода к произвольному debugger stop: EHABI обслуживает runtime exception propagation и допускает CANTUNWIND. Существование записи не доказывает пригодную инструкцию восстановления кадра; исключения для leaf/prologue сценариев относятся к своей модели. Эти два стандарта решают разные задачи, а не противоречат друг другу. [25](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/ehabi32/ehabi32.rst)

Разделение подтверждается кодом LLVM23: Debug CFI выбирается отдельно от endFunction решений о CantUnwind/personality. Но source-level возможность ещё не означает включение пути всеми нужными настройками конкретного compiler. Следующий опыт должен проверить emitted CFI, final linker retention и caller values. Frontend не должен ручным образом вычислять offsets после будущего register allocation. [26](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/lib/CodeGen/AsmPrinter/ARMException.cpp)

Clang22 контроль поддерживает осуществимость: отключение runtime unwind tables сохранило `.debug_frame` с тремя FDE, а `-funwind-tables` добавил undefined `__aeabi_unwind_cpp_pr0`. Это основание отказаться от автоматического включения EHABI ради GDB, но не готовая команда для LLVM23. Исторические советы maintainers2014 полезны именно как напоминание о меняющихся flags и условиях, а не нормативная инструкция сегодня. [20](https://lists.llvm.org/pipermail/llvm-dev/2014-February/070119.html)

Frame pointer тоже не достаточен: нужен работающий обычный стек с caller locals, несколькими return paths и рекурсией. После этого расширяется поддержка. Exception frames, ISR, RTOS, optimized variables и aggregates не включаются в начальную гарантию обычных O0 функций. Проверка структурных ranges в ELF необходима, но не заменяет execution: правильное число FDE не доказывает правильные значения регистров caller. [38](https://llvm.org/docs/CommandGuide/llvm-dwarfdump.html)

Thumb требует различать symbol value и instruction address: AAELF32 задаёт специальное значение младшего бита у STT_FUNC. Нормализация при сравнении PC должна учитывать этот контракт, а не изменять символы произвольно. Для даты исходного исследования использована редакция2025Q4; moving main с более поздней issue date не подменяет историческую нормативную ссылку. [21](https://github.com/ARM-software/abi-aa/blob/2025Q4/aaelf32/aaelf32.rst)

## 5. Артефакты, запуск и подключение

ELF, BIN, source hashes и target profile связываются manifest. GDB использует host symbols/DWARF, а устройство исполняет загруженные bytes. Поэтому красивый breakpoint с правильным basename может относиться к иной firmware. Нужен независимый этап проверки доступных неизменяемых диапазонов, с явной областью гарантии, до source assertions. Механизм сравнения target memory существует, но его точный backend важен. [31](https://gnu.googlesource.com/binutils-gdb/+/d01e823438c7dc264d6885fbbfeace4d8955dcb7/gdb/remote.c)

Особенно опасна формула «compare-sections успешно — значит все байты прочитаны». Документированный qCRC возвращает CRC32 выбранного блока. Совпадение контрольных сумм полезно для обнаружения mismatch, но не является полным byte capture и криптографическим доказательством происхождения. В отчёте нужны method, ranges и ограничения; режим unknown нельзя молча назвать byte-readback. Для строгого D17 проект выбирает подтверждённое побайтовое сравнение; CRC-only сохраняется полезной проверкой с пониженной гарантией и не получает strict PASS. [30](https://sourceware.org/gdb/current/onlinedocs/gdb.html/General-Query-Packets.html)

Прочитанный закреплённый GDB source выбирает непустые SEC_LOAD sections, при `-r` ограничивает их readonly и сравнивает адреса LMA. Remote path может использовать qCRC или fallback. Следовательно, VMA≠LMA требует отдельной проверки исполняемого размещения. Для строгого byte-readback дополнительно проверяются actual packets/capabilities и влияние caches, trusted readonly reads и breakpoint shadows; этого исследования с target не было. [31](https://gnu.googlesource.com/binutils-gdb/+/d01e823438c7dc264d6885fbbfeace4d8955dcb7/gdb/remote.c)

STM32F407 startup нельзя вывести из одного PC. RM0090 Rev17 §§2.4/9.2.1, pp69–70/289–290, описывает BOOT alias, начальные vector fetch и программное MEM_MODE remapping именно для нужного семейства. Онлайн-ссылка может отдавать иную редакцию; исследован локальный PDF с записанным SHA256. RAM/flash профиль должен подтвердить свои stack/vector/startup invariants, а не наследовать универсальный reset sequence. [29](https://www.st.com/resource/en/reference_manual/dm00031020-stm32f405415-stm32f407417-stm32f427437-and-stm32f429439-advanced-armbased-32bit-mcus-stmicroelectronics.pdf)

Launch и attach различаются разрешёнными действиями. Запуск может загружать образ в соответствии с профилем; attach не должен автоматически прошивать или сбрасывать target ради устранения неопределённости. Проверять нужно также серверную конфигурацию, а не только команды клиента: OpenOCD является отдельным участником и владеет target operations. Модель probe, reset wiring и конкретный board sequence остаются G0 условиями. [75](https://openocd.org/doc/html/GDB-and-OpenOCD.html)

Исторический сбой с QEMU `-S` не оправдывает его универсальный запрет: руководство прямо описывает остановленный старт до resume. Вероятные различия runner/async/startup нужно воспроизвести, сохранив фактический stop reason. Так же нельзя переносить результаты netduinoplus2 на F407 board: модель — F405RGT6, а RCC и периферия поддержаны частично. [79](https://www.qemu.org/docs/master/system/gdb.html)

Новая документация не отменяет прежнее измерение нулевого регистра, но сужает вывод до версии и проверенных свойств. Частичный RCC reset/enable не означает полный clock model; ограниченная модель может быть полезна для source mapping и CPU, оставаясь непригодной для аппаратной приёмки GPIO, таймингов и слотов probe. cLab отдельно требует завершающегося результата; GDB endpoint платформы не подтверждён. [81](https://www.qemu.org/docs/master/system/arm/stm32.html)

Runner — ещё одна часть цепочки достоверности. Async stop обычно не имеет command token, а `*running` может повторяться. Предлагается учитывать session/inferior/thread/execution generation, создавать pendingAction до отправки continue и инвалидировать старые handles после resume. Принимается ожидаемая причина и checkpoint, а не любой SIGTRAP или красивый прежний frame. Это проектное решение, основанное на реальном устройстве MI. [66](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Async-Records.html)

## 6. Проверка D01–D20 и решения для спецификации

Подготовительные проверки дают полезные контрпримеры, но ни один D-ID интеграции пока не получает PASS. Нет final firmware ELF «луча», ARM-GDB session, QEMU run или аппаратного запуска. Документ, reference coordinate model, C object control, final ELF inspection и execution отвечают на разные вопросы. `llvm-dwarfdump --verify` проверяет структуру, а не соответствие конкретного числа исходной декларации в живом caller frame. [38](https://llvm.org/docs/CommandGuide/llvm-dwarfdump.html)

| Группа | Необходимое свидетельство | Текущий статус |
|---|---|---|
| D01–D03 | Реальные адресные/символьные/source точки на подтверждённом образе | NOT TESTED |
| D04–D09 | Step/next/finish, ordinary stack, ветви/циклы и machine step | NOT TESTED |
| D10 | Actual frontend spans, lowering origins, paths/remap и source stop | NOT TESTED; reference model отдельно выполнена |
| D11–D15 | Frame/declaration/type/value, scalar limits, RESULT=16, shadowing/ranges | NOT TESTED; C DIE control отдельно выполнен |
| D16–D18 | Attach trace, выбранная assurance memory comparison и final ELF/BIN | NOT TESTED |
| D19–D20 | Отрицательные ответы, stale events, deadlines, bounded cleanup своих процессов | NOT TESTED |

Для D11–D15 oracle задаёт ожидаемую декларацию и математическое значение независимо от emitter. На одном checkpoint проверяется старое значение до присваивания, после реального шага — новое; caller x нельзя подменять callee x. Негативный случай должен специально обнаружить чтение одноимённого global. Символьная и scope инспекция делает такую проверку содержательной. [62](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Symbols.html)

Verifier и debugify нужны на своём уровне. Первый обнаруживает недопустимые descriptors/locations, включая конфликтующие аргументы; второй проверяет сохранность metadata при transformations. Synthetic debugify не является semantic oracle, а обычная проверка может пропускать modules с существующей DI. Сначала нужно знать, какой режим действительно выполняется, затем отдельно проверять пользовательские locations и values. [48](https://llvm.org/doxygen/Debugify_8cpp_source.html)

Сразу исправить в R-DEBUG-1 следует проверяемые ошибки предположений: убрать заданное без основания initializer binding; сделать C-keyword identifiers обязательным compatibility случаем; закрепить `.debug_frame`; разделить CRC32 и byte-readback, LMA и execution VMA; принимать MI stop по актуальному состоянию. Неопределённые язык/board решения сохраняются условиями, а не закрываются количеством найденных ссылок. Запрет смешивания record models и structural verification дают конкретную основу негативным emitter fixtures. [46](https://llvm.org/doxygen/Verifier_8cpp_source.html)

Следующий шаг реализации: найти настоящий compiler/build, закрепить toolchain, проверить минимальный declare/value модуль, затем пройти P0 и P1 на одном выбранном профиле. Критерий успеха — воспроизводимый отчёт с expected/actual и границами покрытия. Если поддержанный живой scalar недоступен на обязательном O0 checkpoint, full не принят; корректный fallback обязан объяснить ограничение и сохранить pending статус. Ограниченность GDB minimal не должна маскировать невыполненную scalar гарантию. [59](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Unsupported-Languages.html)

## Sources

[20] [Историческое LLVM обсуждение unwind flags, 2014](https://lists.llvm.org/pipermail/llvm-dev/2014-February/070119.html)
[21] [AAELF32 2025Q4](https://github.com/ARM-software/abi-aa/blob/2025Q4/aaelf32/aaelf32.rst)
[23] [AADWARF32 2025Q4](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/aadwarf32/aadwarf32.rst)
[25] [EHABI32 2025Q4](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/ehabi32/ehabi32.rst)
[26] [LLVM23.1 ARMException.cpp](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/lib/CodeGen/AsmPrinter/ARMException.cpp)
[27] [LLVM23.1 DebugInfo C API](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/include/llvm-c/DebugInfo.h)
[28] [LLVM23.1 SourceLevelDebugging](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/docs/SourceLevelDebugging.md)
[29] [ST RM0090, локально исследован Rev17](https://www.st.com/resource/en/reference_manual/dm00031020-stm32f405415-stm32f407417-stm32f427437-and-stm32f429439-advanced-armbased-32bit-mcus-stmicroelectronics.pdf)
[30] [GDB General Query Packets: qCRC](https://sourceware.org/gdb/current/onlinedocs/gdb.html/General-Query-Packets.html)
[31] [GDB remote.c, commit d01e823](https://gnu.googlesource.com/binutils-gdb/+/d01e823438c7dc264d6885fbbfeace4d8955dcb7/gdb/remote.c)
[33] [LLVM Language Reference](https://llvm.org/docs/LangRef.html)
[35] [LLVM Assignment Tracking](https://llvm.org/docs/AssignmentTracking.html)
[36] [LLVM How to Update Debug Info](https://llvm.org/docs/HowToUpdateDebugInfo.html)
[38] [llvm-dwarfdump](https://llvm.org/docs/CommandGuide/llvm-dwarfdump.html)
[39] [LLVM Key Instructions Debug Info](https://llvm.org/docs/KeyInstructionsDebugInfo.html)
[40] [LLVM Instruction Referencing](https://llvm.org/docs/InstrRefDebugInfo.html)
[42] [DWARF4 §§2.6/4.1](https://dwarfstd.org/doc/DWARF4.pdf)
[46] [LLVM verifier implementation, current](https://llvm.org/doxygen/Verifier_8cpp_source.html)
[48] [LLVM Debugify implementation, current](https://llvm.org/doxygen/Debugify_8cpp_source.html)
[53] [ANTLR CodePointCharStream](https://www.antlr.org/api/Java/org/antlr/v4/runtime/CodePointCharStream.html)
[54] [ANTLR Token](https://www.antlr.org/api/Java/org/antlr/v4/runtime/Token.html)
[56] [Kotlin characters](https://kotlinlang.org/docs/characters.html)
[58] [GDB Source Path](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Source-Path.html)
[59] [GDB Unsupported Languages](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Unsupported-Languages.html)
[62] [GDB Symbols](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Symbols.html)
[63] [GDB Automatic Language Selection](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Automatically.html)
[64] [GDB/MI Output Syntax](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Output-Syntax.html)
[66] [GDB/MI Async Records](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Async-Records.html)
[75] [OpenOCD GDB Integration](https://openocd.org/doc/html/GDB-and-OpenOCD.html)
[79] [QEMU GDB Usage](https://www.qemu.org/docs/master/system/gdb.html)
[81] [QEMU STM32 Models](https://www.qemu.org/docs/master/system/arm/stm32.html)
