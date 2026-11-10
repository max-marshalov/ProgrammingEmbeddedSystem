# Интеграция GDB в «луч»: архитектура и доказательства для R-DEBUG-1

Отладку следует встроить в существующий LLVM pipeline и сначала принять обычные функции без оптимизаций, при O0: P0 для остановок, шагов и стека, P1 для скалярных переменных. Достоверное значение требует согласия исходной декларации, исполняемого образа, текущего остановленного кадра и размещения объекта. LLVM связывает исходные сущности с машинной программой; DWARF хранит их отладочное описание. Для начального профиля отдельный протокол переменных и специальный firmware runtime не нужны. [32](https://llvm.org/docs/SourceLevelDebugging.html)

Исследование начато 2026-10-29 и продолжено 2026-11-10. [Контрольные опыты](../experiments/gdb/README.md) выполнены 29 октября; среда сегодня повторно не проверялась. На исследованном main компилятор «луча» не найден, final firmware и ARM-GDB/QEMU/STM32-сессии не выполнялись. Все D01–D20 интеграции остаются NOT TESTED. Подробности и 85 первичных страниц/файлов собраны в [шести досье и реестре](../gdb-integration/README.md).

## 1. Готовность проекта и совместимость инструментов

GDB на хосте читает ELF — файл машинной программы с символами и отладочными секциями. Сервер предоставляет регистры, память и управление исполнением устройства. Для STM32 эту роль может выполнять OpenOCD с подходящим адаптером; требуется сборка GDB, знающая целевой процессор. G0, этап проверки готовности, устанавливает реальные возможности инструментов. [75](https://openocd.org/doc/html/GDB-and-OpenOCD.html)

В [R-DEBUG-1](../../specs/2026-10-29-gdb-integration.md) SourceManager, debug emitter и DebugSession обозначают предлагаемые обязанности. Сначала нужно найти реальные parser, промежуточное представление IR, codegen и build invocation, затем использовать существующий интерфейс к LLVM. Native DIBuilder удобен при уже имеющемся binding. [44](https://llvm.org/doxygen/classllvm_1_1DIBuilder.html)

Альтернатива для проекта — текстовый IR с declare/value records и проверкой фактическим parser. [28](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/docs/SourceLevelDebugging.md)

JNI — интерфейс JVM с native-кодом; новый слой ради повторения tutorial не является условием отладки.

Header точного LLVM23.1 тега содержит создание auto/parameter descriptors и вставку declare/value records с предусловием нового debug format. Это документальная API-поверхность, а не доказательство её доступности выбранному Kotlin binding. Минимальный G0 probe должен пройти настоящий parser/verifier и ARM backend; для binding также проверяется совместимость с загруженной native library. [27](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/include/llvm-c/DebugInfo.h)

Разделять следует `published`, `installed` и `compatible`: опубликованная версия, установленный executable и проверенный сценарий. Manifest хранит путь, полную версию/build, target и существенные параметры. LLVM различает development main, release branch и final tag; moving doxygen полезен для навигации, но не заменяет закреплённый контракт версии. [19](https://llvm.org/docs/HowToReleaseLLVM.html)

В [PATH-аудите](../experiments/gdb/tool-capabilities-result.json) Clang22.1.7 создал ARM objects. Найденный GDB17.2 имел Python, но отказал в `set architecture arm`; после следующей успешной команды общий batch exit code остался 0. G0 проверяет отдельную ошибку и итоговую architecture. Наличие Python, подходящего имени executable или нулевого exit code недостаточно.

Начальный smoke последовательно проходит минимальный IR, ARM object, final link, symbols/lines/frames и offline открытие ELF. `llvm-dwarfdump --verify` проверяет структурные инварианты DWARF. Пользовательские значения и исполнение проверяются отдельно, на следующих уровнях. [38](https://llvm.org/docs/CommandGuide/llvm-dwarfdump.html)

## 2. Координаты, пути и происхождение кода

Координата должна обозначать неизменённые исходные байты. ANTLR CodePointCharStream считает Unicode code points. Kotlin `Char` — единица UTF-16; символ вне BMP занимает два `Char`. UTF-8 задаёт ещё одну длину. Даже ASCII token после Unicode-комментария получает разные code-point, String и byte offsets. [53](https://www.antlr.org/api/Java/org/antlr/v4/runtime/CodePointCharStream.html) [56](https://kotlinlang.org/docs/characters.html)

Предлагаемый `SourceSpan(fileId, beginByte, endByte)` использует полуоткрытый конец и единую таблицу перевода фактического CharStream. Token.stopIndex включителен, optional indices могут отсутствовать. Для EOF, synthetic token и parser recovery нужны отдельные правила: `stop+1` не является универсальным переводом, особенно при отрицательном индексе или иной единице измерения. [54](https://www.antlr.org/api/Java/org/antlr/v4/runtime/Token.html)

SourceManager владеет оригинальными bytes, декодированием и таблицей строк. Modern CharStreams поддерживает non-BMP ввод и явную обработку decoding errors. Политика ошибок и CRLF закрепляется до вычисления spans; тесты должны различать byte offset и номер строки, не полагаясь на удачное совпадение LF/ASCII fixtures. [55](https://www.antlr.org/api/Java/org/antlr/v4/runtime/CharStreams.html)

После фиксации координат нельзя скрыто преобразовывать текст. Kotlin `trimIndent`/`trimMargin` создают изменённый результат и нормализуют разделители строк. Такая подготовка compiler input способна оставить арифметически корректные offsets, относящиеся уже к другому содержимому. Исходный файл и его hash сохраняются до конца сборки. [57](https://kotlinlang.org/docs/strings.html)

[Python reference model](../experiments/gdb/source-coordinates-result.json) с кириллицей, emoji и CRLF дала для `let` code-point18, UTF-16index19 и UTF-8byte31, строка2; для `return` —35,36 и48, строка3. Это проверка модели, не ANTLR/Kotlin. D10 должен извлечь настоящие tokens и сравнить с независимыми диапазонами, включая пустой файл, EOF и отсутствие последнего newline.

Lowering переносит происхождение операции вместе с декларацией и scope. `DILocation` требует допустимого lexical/subprogram scope; одной пары line/column недостаточно. [33](https://llvm.org/docs/LangRef.html)

Для проекта condition, call, assignment и return должны давать объяснимые checkpoints. Служебным startup/runtime инструкциям не назначается выдуманная соседняя строка. [36](https://llvm.org/docs/HowToUpdateDebugInfo.html)

При transform без однозначного происхождения LLVM допускает удаление или изменение debug location вместо выдуманного соответствия. Потерянная позиция пользовательского вычисления и честное отсутствие позиции у служебного действия — разные случаи. [36](https://llvm.org/docs/HowToUpdateDebugInfo.html)

GDB source directories и substitute-path находят перенесённый файл, но не подтверждают его содержание. Manifest связывает логический путь с source hash и сборкой. D10 проверяет одинаковые basename, пробелы, Unicode path, перенос дерева и подменённый файл. Remap меняет поиск, сохраняя требование совпадения исходников. [58](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Source-Path.html)

## 3. LLVM, DWARF и значения переменных

Переменная имеет исходный тип, область и идентичность, связанную с текущим значением либо адресом. LLVM предоставляет compile unit/file, subprogram, lexical blocks, types, variable descriptors и locations. Frontend сообщает семантические связи; backend определяет хранение после instruction selection и register allocation. Одного пользовательского имени для идентичности недостаточно. [32](https://llvm.org/docs/SourceLevelDebugging.html)

Минимальный LLVM23 путь declare/value подтверждён документацией точного тега. Declare описывает адрес объекта, value — значение; новые records и legacy debug intrinsics запрещено смешивать в module. Textual emitter проверяется фактическим parser, API emitter — доступным binding. Похожий current пример не становится грамматикой выбранной версии. [28](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/docs/SourceLevelDebugging.md)

Assignment tracking полезен для сопровождения assignments через stores, но не обязан предшествовать простому O0. Он требует DIAssignID и соответствующего pipeline; произвольный `opt` не подразумевает declare-to-assign. Расхождение current примеров `#dbg_assign` — повод для pinned parser probe, а не доказанный дефект LLVM23. Усложнение оправдано реальными transforms выбранного compiler. [35](https://llvm.org/docs/AssignmentTracking.html)

Режимы line/full принимаются по возможностям. Clang line-tables-only поддерживает function/file/line traces без locals/parameters. Отсутствие variable DIE, записей описания переменных DWARF, ожидаемо; отсутствие полного subprogram DIE само по себе не отвергает P0: symbols дают имена, frame information — стек. Full требует работающих scalar descriptors и locations. [41](https://clang.llvm.org/docs/UsersManual.html)

В [Clang22 ARM controls](../experiments/gdb/clang-arm-result.json) порядок `-gdwarf-4` и `-gline-tables-only` менял debug level. Full дал семь variable DIE, два formal_parameter DIE и однобайтный `_Bool`; line сохранил таблицы строк и три frame entries без variable/parameter DIE. Это измерение C compiler22.1.7, требующее проверки артефакта; универсальная последовательность flags для LLVM23 из него не следует.

Существующее корректное SSA tracking, отслеживание значений промежуточного представления, сохраняется. Если его нет, устойчивые O0 stack slots упрощают старт. Slot не делает переменную volatile и не устанавливает lifetime. DWARF различает scope и меняющиеся location ranges, поэтому выделенная память ещё не означает доступного значения до инициализации или после выхода из области. [42](https://dwarfstd.org/doc/DWARF4.pdf)

P1 следует [снимку языка, §§2.1/2.6](../inputs/gdb/second-steps/docs/language_spec.md): i8/i16/i32, u8/u16/u32 и bool, параметры, let/static. Проверяются исходные size/encoding, signedness и storage; SSA i1 не объявляет память однобитной. Нужны отрицательные границы signed, старший бит/максимум unsigned, false/true и принятый однобайтный bool layout. `DIBasicType` описывает исходный тип, не случайный IR контейнер. [33](https://llvm.org/docs/LangRef.html)

Повторный let получает отдельный DeclarationId даже при повторном использовании slot. Однако [§3.2 языкового снимка](../inputs/gdb/second-steps/docs/language_spec.md) не выбирает однозначно binding x в `let x: i32 = x + 1;`. Прежнее предположение о видимости после initializer нельзя выдавать за норму. G0 сохраняет semantic decision/test как условие; baseline использует независимые константы, nested scopes и исчезновение for-init после цикла.

`DW_AT_start_scope` и lexical ranges описывают уже определённую видимость внутри блока, не выбирая семантику. Работу encoding проверяет GDB fixture: до декларации, после инициализации, после выхода из блока, с различающими типами/значениями. Чтение старого объекта или одноимённого global должно специально проваливать тест. [42](https://dwarfstd.org/doc/DWARF4.pdf)

`DW_LANG_C99` остаётся кандидатом ограниченной scalar совместимости. GDB minimal для неподдержанных языков даёт ограниченные expressions; код языка compilation unit не создаёт parser «луча». Saturating operators, `as` и builtins не входят в обещание C-профиля. Полная поддержка выражений — отдельная задача. [59](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Unsupported-Languages.html)

После выбора frame fixture фиксирует фактический working language (`show language`) при принятой manual/auto policy. Ручной выбор отключает смену языка по кадрам; auto в неизвестном контексте может сохранить прежний язык, поэтому одного DW_LANG или suffix недостаточно. [61](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Manually.html) [63](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Automatically.html)

В [keywords «луча», §1.1](../inputs/gdb/second-steps/docs/language_spec.md) `auto`/`long` не зарезервированы. P1 проверяет их как local/global/function через работающую quoting, qualification или symbol API форму. GDB symbol/scope inspection используется рядом со значением, чтобы одноимённый объект не маскировал ошибку lookup. Переименование fixture ради прохода скрывает дефект совместимости. [62](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Symbols.html)

После register allocation параметр может перейти из входного регистра в slot, а регистр получить другое значение. Frontend не назначает окончательный machine register; потерянное location становится недоступным. На обязательном O0 checkpoint живой поддержанный scalar обязан читаться. Для неохваченного промежуточного prologue PC (счётчика команд) допустима явная unavailable-диагностика. [40](https://llvm.org/docs/InstrRefDebugInfo.html)

## 4. Стек ARM и границы поддержки

Чтобы прочитать caller local, GDB сначала восстанавливает контекст caller. Правила CFI, call frame information, описывают нужное состояние по диапазонам PC. AADWARF32 редакции2025Q4, issue2026-01-23, требует `.debug_frame` от применимых producers relocatable files и задаёт CFA, canonical frame address, через call-site SP предыдущего кадра. Для выбранного Arm32 профиля host CFI обязательна. [23](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/aadwarf32/aadwarf32.rst)

Наличие `.ARM.exidx` кажется удобной заменой, но EHABI обслуживает runtime exception propagation и допускает CANTUNWIND. Запись не гарантирует пригодного восстановления при debugger stop. Стандарты решают разные задачи. Следует сохранять host CFI и не подключать автоматически exception runtime ради GDB. [25](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/ehabi32/ehabi32.rst)

ARMException точного LLVM23 тега выбирает Debug CFI отдельно от CantUnwind/personality. Это поддерживает архитектуру, но не доказывает её включение любыми flags. Нужны emitted object, final linker retention и caller values. Ручные frontend offsets создадут ненадёжную вторую модель будущего machine layout. [26](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/lib/CodeGen/AsmPrinter/ARMException.cpp)

В [C object control](../experiments/gdb/clang-arm-result.json) отключение runtime unwind tables сохранило `.debug_frame` с тремя entries и без undefined runtime symbols; `-funwind-tables` добавил `__aeabi_unwind_cpp_pr0`. Это довод против автоматического флага/personality stubs, не исполненный final link «луча». Non-allocatable debug sections объектов также ещё не доказывают свойства final segments.

AAPCS32, часть бинарного контракта вызовов ABI, определяет alignment и сохранение регистров, оставляя frame-chain policy платформе. [24](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/aapcs32/aapcs32.rst)

В прочитанном current ARMFrameLowering backend строит CFI по фактическому прологу; это не испытание LLVM23. [9](https://raw.githubusercontent.com/llvm/llvm-project/main/llvm/lib/Target/ARM/ARMFrameLowering.cpp)

Один frame pointer недостаточен. Предлагаемая приёмка сопоставляет rules с disassembly и выполняет цепочку функций, рекурсию, разные возвраты, выбор caller и чтение его отличающихся locals.

В [предлагаемом CFI fixture](../gdb-integration/03-arm-unwind-and-artifacts.md) различающиеся контрольные значения кадров и поддержанные instruction-PC checkpoints вокруг сохранения LR (адреса возврата) и изменения SP (указателя стека) проверяют соответствующие CFI rules; гарантии чтения на каждом prologue PC это не вводит.

`finish` реально исполняет callee до возврата. MI `-exec-return` меняет контекст без исполнения inferior и не заменяет эту проверку. Ordinary stack не принимает ISR/HardFault, exception frames, RTOS и FPU context switching. Начальные гарантии ограничены обычными O0 функциями; расширения требуют своих fixtures. [67](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Program-Execution.html)

## 5. Артефакты, запуск и подключение

Одна сборка связывает source hashes, final ELF, производный BIN, linker/startup и профиль устройства. GDB использует host symbols/DWARF. Raw binary output от objcopy теряет symbols и relocations, поэтому требовать DWARF внутри BIN неправильно. Происхождение пары ELF/BIN необходимо, но не подтверждает исполняемые устройством байты. [5](https://llvm.org/docs/CommandGuide/llvm-objcopy.html)

D18 проверяет final ELF: `.debug_*` без SHF_ALLOC и вне PT_LOAD, сохранённые symbols/CFI, load ranges и runtime dependencies. NOLOAD недостаточно: LLD задаёт ему SHT_NOBITS, что не тождественно non-allocatable section. Object control не устанавливает конечные segment flags или зависимости реальной линковки. [6](https://lld.llvm.org/ELF/linker_script.html)

AAELF32 задаёт младший бит Thumb function symbol value. Его нельзя напрямую сравнивать с instruction address. Нормализация применяется к конкретным PC/symbol comparisons, сохраняя исходные значения; слепое очищение бита во всех metadata/manifest полях способно повредить корректную информацию. [21](https://github.com/ARM-software/abi-aa/blob/2025Q4/aaelf32/aaelf32.rst)

LMA обозначает загрузочное расположение содержимого, VMA — место использования/исполнения. Startup может копировать данные или код; изменяемая `.data` после запуска не обязана совпадать с initializer. Проверяются неизменяемые диапазоны нужной фазы, а при VMA≠LMA — также исполняемая копия. Хеш host ELF этого не доказывает. [15](https://sourceware.org/binutils/docs/ld/Output-Section-LMA.html)

Успешный `compare-sections -r` не всегда означает побайтовый readback. Remote `qCRC` возвращает CRC32 диапазона. Match полезен для обнаружения несоответствий, но не сохраняет все байты и не является криптографической аттестацией. Проектный строгий D17 требует подтверждённого byte-readback; CRC-only остаётся пониженной гарантией без строгого PASS. [30](https://sourceware.org/gdb/current/onlinedocs/gdb.html/General-Query-Packets.html)

Прочитанный GDB `remote.c` выбирает непустые SEC_LOAD sections, при `-r` — SEC_READONLY, сравнивает LMA и использует remote CRC либо fallback. Evidence record хранит версии, sections, address/length, LMA/VMA, halted state и `crc32|byte-readback|unknown`. Строгий режим отдельно подтверждает actual read path, caches, trusted readonly memory и breakpoint shadows. Снимок кода не устанавливает поведение неизвестного server. [31](https://gnu.googlesource.com/binutils-gdb/+/d01e823438c7dc264d6885fbbfeace4d8955dcb7/gdb/remote.c)

Первичное сравнение проводится до software breakpoints, способных менять инструкции; negative D17 обнаруживает контролируемый mismatch. Недоступное чтение сохраняет `firmware identity unverified`, без автоматической перепрошивки attach target. Hardware slots конечны и могут понадобиться next/finish; ресурсная ошибка завершает конкретную проверку, а не скрывается продолжением исполнения. [72](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Set-Breaks.html)

При Cortex-M reset initial MSP (основной указатель стека) и reset entry берутся из vector table. PM0214 описывает эти core-level правила и VTOR, регистр адреса таблицы. Запись только PC не доказывает готовность стека, векторов и runtime initialization. Вход прямо в пользовательский main обходит проверяемый startup. [22](https://www.st.com/resource/en/programming_manual/pm0214-stm32-cortexm4-mcus-and-mpus-programming-manual-stmicroelectronics.pdf)

Для F407 [локальный RM0090 Rev17, June2018](hpr-gap-runtime-01.md), §2.4 pp69–70 и §9.2.1 pp289–290, задаёт BOOT alias, vector fetch по 0/4 и software MEMRMP. Карточка фиксирует хеш PDF; онлайн ST URL может отдавать другую редакцию. Board wiring и текущие BOOT/MEMRMP/VTOR не измерены. Эти предпосылки профиль проверяет на стенде. [29](https://www.st.com/resource/en/reference_manual/dm00031020-stm32f405415-stm32f407417-stm32f427437-and-stm32f429439-advanced-armbased-32bit-mcus-stmicroelectronics.pdf)

| Профиль | Что должен установить | Что нельзя предположить |
|---|---|---|
| F407 flash launch | Probe/transport, разрешённый reset/halt, load, image comparison, startup | Reset sequence из примера другого STM32 |
| RAM launch | Link/load ranges, stack/vector/entry, действия loader/startup | Универсальный reset после load |
| Attach | Host symbols, endpoint, допустимый halt, server hooks, identity assurance | Автоматические programming/reset/PC rewrite |
| QEMU | Machine/version, loader, stopped PC и достигнутый checkpoint | Полный reset от generic loader |
| cLab | BIN/completion/checksum flow проекта | Подтверждённый GDB endpoint |

Это предлагаемая структура профилей; команды определяются на G0. OpenOCD считает reset зависимым от системы, поэтому adapter/reset wiring проверяются для платы. Старые RAM адреса [clab-probe](../inputs/gdb/second-steps/experiments/clab-probe/README.md) относятся к конкретному linker/runtime и не становятся defaults любой программы. [78](https://openocd.org/doc/html/Reset-Configuration.html)

Attach требует server audit: OpenOCD исполняет target events при соединении, default gdb-attach включает halt. [76](https://openocd.org/doc/html/CPU-Configuration.html)

D16 проверяет server config/log и допустимое влияние на CPU, включая отсутствие programming/reset. Запрет flash programming может усиливать подготовленный профиль после проверки синтаксиса установленной версии. [77](https://openocd.org/doc-release/html/Server-Configuration.html)

Проектная политика запрещает молча менять внешний server.

Remote и extended-remote также различаются: обычный target remote не поддерживает `run`. Профиль явно задаёт способ подключения и продолжения; запуск firmware, смена host symbols и reconnect не объединяются в одну команду с неясными побочными действиями. [82](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Connecting.html)

QEMU `-S` документирован как ожидание продолжения через GDB. [79](https://www.qemu.org/docs/master/system/gdb.html)

Старый сбой continue нужно воспроизвести с корректным async ожиданием, сохранив версию и transcript, вместо универсального запрета.

Generic loader определяет загрузку и установку PC при cpu-num, но не обещает все Cortex-M startup invariants. [80](https://www.qemu.org/docs/master/system/generic-loader.html)

Netduinoplus2 моделирует F405RGT6; master документация описывает частичные RCC reset/enable и ограничения peripherals. Исторический нулевой регистр не означает отсутствия RCC во всех версиях. QEMU полезен для CPU/source smoke, но не принимает probe, flash, GPIO, timing и физические лимиты F407. [81](https://www.qemu.org/docs/master/system/arm/stm32.html)

[cLab](../inputs/gdb/second-steps/knowledge-base/itmo-clab-contract.md) выдаёт результат через завершённую trace, checksum и сигнал завершения/reset. Интерактивный park fixture этому не соответствует. Общему алгоритму нужны отдельные проверочные оболочки; GDB endpoint cLab неподтверждён, а emulator run не является его проверкой.

## 6. Проверка D01–D20 и решения для спецификации

Runner принимает наблюдаемую остановку, не успешную отправку команды. В MI, машинном интерфейсе GDB, token коррелирует result record, а async events обычно tokenless. `^done`/`^running` не означают достижения checkpoint. Предлагаемая модель хранит session/artifact/inferior/thread и execution generation; generation — локальный учёт tooling, который не извлекается из stop и сам не доказывает его свежесть. [64](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Output-Syntax.html) [65](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Result-Records.html)

PendingAction создаётся до execution command, чтобы не потерять быстрый stop во время обработки command result или подготовки ожидания. Предлагаемый обработчик читает records по порядку, привязывает их к экземпляру сеанса и завершает предыдущий action до следующего. MI допускает повторные `*running` и описывает stop reasons. [66](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Async-Records.html)

Проектный обработчик не завершает ожидание по повторному `*running`, принимает stop по reason, breakpoint/PC/function/source и контексту; неоднозначная корреляция не засчитывается, а задержанные события проверяются D19 transcript fixtures.

Async mode задаётся до run/attach и проверяется на target. [85](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Asynchronous-and-non_002dstop-modes.html)

После resume frames/values инвалидируются; caller выбирается заново. Python Frame API связывает валидность объекта с существованием inferior frame. Если Python доступен в принятом ARM GDB, typed events/frames удобны; иначе нужен полноценный MI parser records, tuples/lists, escaping и streams. Regex human CLI не является устойчивым интерфейсом значений. [70](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Frames-In-Python.html)

Процессы запускаются через argv; MI commands используют отдельное кодирование параметров, C-string escaping и options. D19 включает пробелы, Unicode, кавычки, backslashes и ведущий дефис. Правильный span не защищает от команды breakpoint или загрузки файла, испорченной неверным encoding. [68](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Input-Syntax.html)

Для startup, connect, stop и shutdown нужны отдельные deadlines и общий предел. stdout/stderr постоянно вычитываются: Java Process предупреждает о блокировке pipe buffers. Timeout сохраняет последнюю стадию/события, отклоняет pending action и запускает ограниченный teardown. Фиксированный sleep не доказывает готовность сервера или остановку CPU. [51](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/Process.html)

Cleanup различает собственные GDB/QEMU/OpenOCD и внешний server. ProcessHandle допускает reuse PID и асинхронное изменение состояния; descendants — snapshot. Kill по имени executable недопустим. D20 проверяет сбой до connect, позднего потомка, зависший shutdown и сохранение чужого server; механизм зависит от ОС. [52](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/ProcessHandle.html)

Auto-loading safe-path задаёт доверенные каталоги scripts. Воспроизводимый runner фиксирует разрешённые scripts и локальные настройки, не расширяя доверие глобально ради теста. Это отделяет управление firmware от неявного исполнения постороннего project/source script при открытии файла. [74](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Auto_002dloading-safe-path.html)

Статическая проверка дополняет oracle: verifier находит недопустимые metadata, dwarfdump проверяет DWARF, debugify — сохранение информации в своём режиме. Обычный synthetic check может пропускать modules с существующей DI. Execution oracle независимо связывает marker, фазу до/после инструкции, declaration, frame, тип и математически известное значение. [36](https://llvm.org/docs/HowToUpdateDebugInfo.html) [38](https://llvm.org/docs/CommandGuide/llvm-dwarfdump.html)

| Критерии R-DEBUG-1 | Следующее различающее доказательство | Статус интеграции |
|---|---|---|
| D01–D03 | Address/symbol/source breakpoints и continue на проверенном образе | NOT TESTED |
| D04–D06 | Step/next/finish с реальными callee/caller transitions | NOT TESTED |
| D07–D09 | Ordinary stack, recursion/return paths, ветви/циклы и machine step | NOT TESTED |
| D10 | Frontend spans, origins, Unicode/CRLF/EOF и remap | NOT TESTED; reference model отдельно выполнена |
| D11–D15 | Scalars, caller values, RESULT=16, shadowing и location transitions | NOT TESTED; C metadata control отдельно выполнен |
| D16 | Attach без programming/reset/PC rewrite, включая server hooks | NOT TESTED |
| D17 | Доказанные byte-readback ranges, VMA/LMA и controlled mismatch | NOT TESTED; CRC-only не strict PASS |
| D18 | Final ELF/BIN, segments, linker retention, runtime dependencies | NOT TESTED; ARM objects исследованы |
| D19–D20 | Negative responses, stale events, deadlines, logs и owned cleanup | NOT TESTED |

Порядок реализации:

1. Найти compiler/build и закрыть G0.
2. Доказать P0 на одном точном launch profile.
3. Принять P1 со всеми scalar/type/scope assertions.

Недоступный живой scalar на обязательном O0 checkpoint означает непринятый full. Открыты initializer binding, C-profile с исходными именами, actual LLVM23 parser/binding, final link и board flow. Детали runner и приёмки сохранены в [досье05](../gdb-integration/05-gdb-state-and-runner.md) и [досье06](../gdb-integration/06-toolchain-and-acceptance.md).

Будущая поддержка оптимизаций должна расширять tracking и fixtures, сохраняя тот же критерий правдивого значения по PC. Агрегаты, exception contexts и IDE UI добавляются после принятого ядра, не скрывая незакрытые P1 cases. Каждый отчёт хранит revision/D-ID, profile, версии/пути tools, source/artifact identity, ranges/method, argv, stop/PC/frame, expected/actual и cleanup outcome.

## Sources

[5] [llvm-objcopy](https://llvm.org/docs/CommandGuide/llvm-objcopy.html)

[6] [LLD linker scripts](https://lld.llvm.org/ELF/linker_script.html)

[9] [LLVM ARMFrameLowering, current source](https://raw.githubusercontent.com/llvm/llvm-project/main/llvm/lib/Target/ARM/ARMFrameLowering.cpp)

[15] [GNU ld: VMA/LMA](https://sourceware.org/binutils/docs/ld/Output-Section-LMA.html)

[19] [LLVM release process](https://llvm.org/docs/HowToReleaseLLVM.html)

[21] [AAELF32 2025Q4](https://github.com/ARM-software/abi-aa/blob/2025Q4/aaelf32/aaelf32.rst)

[22] [ST PM0214 Cortex-M4](https://www.st.com/resource/en/programming_manual/pm0214-stm32-cortexm4-mcus-and-mpus-programming-manual-stmicroelectronics.pdf)

[23] [AADWARF32 2025Q4](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/aadwarf32/aadwarf32.rst)

[24] [AAPCS32 2025Q4](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/aapcs32/aapcs32.rst)

[25] [EHABI32 2025Q4](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/ehabi32/ehabi32.rst)

[26] [LLVM23 ARMException.cpp](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/lib/CodeGen/AsmPrinter/ARMException.cpp)

[27] [LLVM23 DebugInfo C API](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/include/llvm-c/DebugInfo.h)

[28] [LLVM23 SourceLevelDebugging](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/docs/SourceLevelDebugging.md)

[29] [ST RM0090; исследована локальная Rev17](https://www.st.com/resource/en/reference_manual/dm00031020-stm32f405415-stm32f407417-stm32f427437-and-stm32f429439-advanced-armbased-32bit-mcus-stmicroelectronics.pdf)

[30] [GDB qCRC protocol](https://sourceware.org/gdb/current/onlinedocs/gdb.html/General-Query-Packets.html)

[31] [GDB remote.c, d01e823](https://gnu.googlesource.com/binutils-gdb/+/d01e823438c7dc264d6885fbbfeace4d8955dcb7/gdb/remote.c)

[32] [LLVM source debugging](https://llvm.org/docs/SourceLevelDebugging.html)

[33] [LLVM LangRef](https://llvm.org/docs/LangRef.html)

[35] [LLVM assignment tracking](https://llvm.org/docs/AssignmentTracking.html)

[36] [LLVM debug-info preservation](https://llvm.org/docs/HowToUpdateDebugInfo.html)

[38] [llvm-dwarfdump](https://llvm.org/docs/CommandGuide/llvm-dwarfdump.html)

[40] [LLVM instruction referencing](https://llvm.org/docs/InstrRefDebugInfo.html)

[41] [Clang debug modes](https://clang.llvm.org/docs/UsersManual.html)

[42] [DWARF4](https://dwarfstd.org/doc/DWARF4.pdf)

[44] [LLVM DIBuilder](https://llvm.org/doxygen/classllvm_1_1DIBuilder.html)

[51] [Java Process](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/Process.html)

[52] [Java ProcessHandle](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/ProcessHandle.html)

[53] [ANTLR CodePointCharStream](https://www.antlr.org/api/Java/org/antlr/v4/runtime/CodePointCharStream.html)

[54] [ANTLR Token](https://www.antlr.org/api/Java/org/antlr/v4/runtime/Token.html)

[55] [ANTLR CharStreams](https://www.antlr.org/api/Java/org/antlr/v4/runtime/CharStreams.html)

[56] [Kotlin characters](https://kotlinlang.org/docs/characters.html)

[57] [Kotlin strings](https://kotlinlang.org/docs/strings.html)

[58] [GDB source paths](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Source-Path.html)

[59] [GDB unsupported languages](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Unsupported-Languages.html)

[61] [GDB manual working-language selection](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Manually.html)

[62] [GDB symbols/scopes](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Symbols.html)

[63] [GDB automatic language inference](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Automatically.html)

[64] [GDB/MI output syntax](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Output-Syntax.html)

[65] [GDB/MI result records](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Result-Records.html)

[66] [GDB/MI async records](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Async-Records.html)

[67] [GDB/MI execution](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Program-Execution.html)

[68] [GDB/MI input syntax](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Input-Syntax.html)

[70] [GDB Python frames](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Frames-In-Python.html)

[72] [GDB breakpoints](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Set-Breaks.html)

[74] [GDB auto-loading safe-path](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Auto_002dloading-safe-path.html)

[75] [OpenOCD GDB integration](https://openocd.org/doc/html/GDB-and-OpenOCD.html)

[76] [OpenOCD target events](https://openocd.org/doc/html/CPU-Configuration.html)

[77] [OpenOCD server configuration, release manual](https://openocd.org/doc-release/html/Server-Configuration.html)

[78] [OpenOCD reset configuration](https://openocd.org/doc/html/Reset-Configuration.html)

[79] [QEMU GDB](https://www.qemu.org/docs/master/system/gdb.html)

[80] [QEMU generic loader](https://www.qemu.org/docs/master/system/generic-loader.html)

[81] [QEMU STM32 models](https://www.qemu.org/docs/master/system/arm/stm32.html)

[82] [GDB remote connections](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Connecting.html)

[85] [GDB MI async/non-stop](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Asynchronous-and-non_002dstop-modes.html)
