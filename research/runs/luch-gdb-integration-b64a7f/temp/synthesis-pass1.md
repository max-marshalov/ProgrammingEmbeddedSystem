# Интеграция GDB в «луч»: архитектура и доказательства для R-DEBUG-1

Рекомендую встраивать отладку в существующий LLVM pipeline и сначала принять обычные функции при O0: P0 для остановок, шагов и стека, P1 для скалярных переменных. Достоверное значение требует согласия четырёх вещей: исходной декларации, реально исполняемого образа, текущего остановленного кадра и актуального размещения объекта. LLVM/DWARF описывает исходные сущности и их связь с машинной программой; отдельный протокол переменных или firmware runtime для начального профиля не нужен. [32](https://llvm.org/docs/SourceLevelDebugging.html)

Материал объединяет исследования от 2026-10-29 и уточнения от 2026-11-10. Локальные измерения выполнены 29 октября и сохранены как [контрольные опыты](../../../experiments/gdb/README.md); они не объявляются повторными испытаниями сегодняшней среды. В исследованном main компилятор «луча» не найден, final firmware и ARM-GDB/QEMU/STM32-сессии не выполнялись. Все D01–D20 реальной интеграции остаются NOT TESTED. Подробности и все85 первичных страниц/файлов доступны через [шесть досье и реестр](../../../gdb-integration/README.md).

## 1. Готовность проекта и совместимость инструментов

GDB работает на хосте с ELF, символами и DWARF, а сервер предоставляет регистры, память и управление исполнением target. Для физического STM32 сервером может быть OpenOCD, связанный с подходящим probe; его документация требует GDB, знающий целевой CPU. Поэтому G0 должен начинаться с фактических возможностей выбранной сборки, а не наличия файла с именем `gdb.exe`. [75](https://openocd.org/doc/html/GDB-and-OpenOCD.html)

В [проекте R-DEBUG-1](../../../../specs/2026-10-29-gdb-integration.md) SourceManager, debug emitter и DebugSession обозначают предлагаемые обязанности. Сначала требуется найти реальные parser, AST/IR, codegen и build invocation, затем подключить metadata через существующий интерфейс. Native DIBuilder полезен при уже имеющемся binding; текстовый IR остаётся допустимым маршрутом. Новый JNI слой ради совпадения с tutorial не является необходимым условием отладки. [44](https://llvm.org/doxygen/classllvm_1_1DIBuilder.html)

Точный header LLVM23.1 содержит создание auto/parameter descriptors и функции вставки declare/value records с предусловием нового debug format. Это устанавливает документальную API-поверхность, но не доказывает её экспонирование Kotlin-библиотекой или корректность ABI вызовов. Минимальный G0 probe должен пройти реальный parser/verifier и ARM backend; при использовании binding дополнительно проверяется совместимость с загруженной native library. [27](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/include/llvm-c/DebugInfo.h)

Разделять следует `published`, `installed` и `compatible`. Официальная публикация версии не устанавливает executable на машине, а установленный executable не гарантирует нужный target или format. В manifest записываются абсолютный путь, полная версия/build, target и существенные параметры. LLVM release process отдельно различает development main, release branch и final tag; moving doxygen не заменяет закреплённый источник выбранной версии. [19](https://llvm.org/docs/HowToReleaseLLVM.html)

Есть измеренный контрпример слабому G0. [PATH-аудит](../../../experiments/gdb/tool-capabilities-result.json) нашёл Clang22.1.7, успешно создавший ARM objects, и GDB17.2 с Python, который отказал в `set architecture arm`. После следующей успешной команды общий batch exit code остался0. Следовательно, проверять нужно отдельную ошибку и итоговую architecture; Python capability и host architecture сами по себе не отвечают на вопрос об ARM support.

Сильный довод в пользу короткого пути — зрелость LLVM и GDB: проекту не требуется придумывать собственный debug format. Но зрелость компонентов не является свидетельством работы их конкретной сборки и связки. Полезный начальный smoke последовательно проверяет минимальный IR, ARM object, final link, symbols/lines/frames и offline открытие ELF. `llvm-dwarfdump --verify` контролирует структурные инварианты DWARF, оставляя execution и пользовательские значения отдельной проверкой. [38](https://llvm.org/docs/CommandGuide/llvm-dwarfdump.html)

Это разделение даёт локализуемые отказы. Если parser отверг record, проблема ещё не относится к GDB. Если offline GDB разрешает исходную функцию, но target не достигает entry, искать нужно в загрузке, startup или исполнении. Если остановка правильная, а caller local неверен, проверяются CFI, scope и location. Такой порядок экономит время и делает минимальный профиль содержательным, даже пока полная IDE интеграция не построена.

## 2. Координаты, пути и происхождение кода

Координаты отладки должны ссылаться на неизменённые исходные байты. Современный ANTLR CodePointCharStream считает Unicode code points, тогда как Kotlin `Char` — единица UTF-16. Символ вне BMP занимает два `Char`; UTF-8 кодирование вводит ещё одну единицу длины. Даже ASCII token после Unicode-комментария получает разные code-point, String и byte offsets. [53](https://www.antlr.org/api/Java/org/antlr/v4/runtime/CodePointCharStream.html) [56](https://kotlinlang.org/docs/characters.html)

Рекомендую хранить `SourceSpan(fileId, beginByte, endByte)` с полуоткрытым концом и одной таблицей перевода фактического CharStream. У Token.stopIndex конец включительный; optional indices могут отсутствовать. Поэтому EOF, synthetic token и восстановление после parser error требуют отдельных правил. Простое `stop+1` неверно, если индекс отсутствует или исходная единица не является байтом. [54](https://www.antlr.org/api/Java/org/antlr/v4/runtime/Token.html)

SourceManager должен владеть оригинальными bytes, политикой декодирования и таблицей строк. Modern CharStreams поддерживает non-BMP ввод и явную обработку decoding errors, поэтому выбор конструктора и error policy входит в контракт frontend. После вычисления spans нельзя незаметно применять преобразования исходного текста: иначе даже правильная арифметика начинает описывать другую последовательность символов. [55](https://www.antlr.org/api/Java/org/antlr/v4/runtime/CharStreams.html)

Для CRLF нужно явно установить, как пара учитывается в line table и как сохраняются byte offsets. Kotlin `trimIndent`/`trimMargin` создают преобразованный результат и нормализуют разделители строк; такие операции не подходят для скрытой подготовки compiler input после фиксации координат. Граница SourceManager должна предотвращать это, а не надеяться на совпадение в обычных LF fixtures. [57](https://kotlinlang.org/docs/strings.html)

В [Python reference model](../../../experiments/gdb/source-coordinates-result.json) пример с кириллицей, emoji и CRLF дал для `let` code-point18, UTF-16index19 и UTF-8byte31 на строке2; `return` начинается соответственно35,36 и48 на строке3. Это проверяет модель перевода, но не запускает ANTLR/Kotlin. D10 должен извлечь реальные tokens и сравнить их с независимо заданными диапазонами, включая пустой файл, EOF и отсутствие последнего newline.

Lowering переносит источник вместе со смыслом операции: исходный statement, декларацию и scope. `DILocation` требует допустимого lexical/subprogram scope, поэтому одной пары line/column недостаточно. Для condition, call, store и return нужны объяснимые места остановки; служебный startup или runtime check не должен случайно наследовать соседнюю пользовательскую строку. [33](https://llvm.org/docs/LangRef.html)

Если transform не может сохранить однозначное происхождение, LLVM допускает корректное удаление или изменение debug location вместо выдуманного соответствия. Решение для «луча» — явная политика source origin и artificial operations, проверяемая после каждого существенного lowering. Она должна различать потерянную позицию пользовательского вычисления и честное отсутствие позиции у служебной инструкции. [36](https://llvm.org/docs/HowToUpdateDebugInfo.html)

GDB source directories и substitute-path помогают найти перенесённый файл, но не подтверждают его содержание. Manifest связывает логический путь с source hash и сборкой. D10 проверяет одинаковые basename, пробелы, Unicode path, перенос дерева и намеренно подменённый файл. Remap меняет путь поиска, сохраняя требование совпадения исходников; удачно найденный чужой текст не является достоверной отладкой. [58](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Source-Path.html)

## 3. LLVM, DWARF и значения переменных

Отладочная переменная — исходный объект с типом и областью, связанный с текущим значением или адресом. LLVM предоставляет compile unit/file, subprogram, lexical blocks, types, variable descriptors и locations. Frontend сообщает эти семантические связи; backend определяет реальное хранение после instruction selection и register allocation. Имя переменной не должно служить её единственной идентичностью. [32](https://llvm.org/docs/SourceLevelDebugging.html)

Для выбранного LLVM23 минимальный путь declare/value подтверждён документацией точного тега. Declare описывает адрес объекта, value — значение; новые records и legacy debug intrinsics запрещено смешивать в одном module. Textual emitter проверяется принятой версией parser, а API emitter — доступным binding. Похожий пример current документации не считается достаточным доказательством принятого синтаксиса. [28](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/docs/SourceLevelDebugging.md)

Assignment tracking полезен для сопровождения assignments через stores и transformations, но не обязан предшествовать простому O0. Он требует связей DIAssignID и соответствующего pipeline; произвольный запуск `opt` не означает автоматического включения declare-to-assign. В исследовании обнаружено расхождение current примеров `#dbg_assign`, а не воспроизведённый дефект LLVM23. Решение — минимальный pinned parser probe и усложнение лишь по подтверждённой потребности. [35](https://llvm.org/docs/AssignmentTracking.html)

Начальные режимы line/full принимаются по возможностям. Clang line-tables-only поддерживает function/file/line traces без locals/parameters. Поэтому отсутствие variable DIE ожидаемо, а отсутствие полного subprogram DIE само по себе не отвергает P0: symbols могут давать имена, CFI — стек. Full требует работающих scalar descriptors и locations, а не только названия emission mode. [41](https://clang.llvm.org/docs/UsersManual.html)

В [шести Clang22 ARM controls](../../../experiments/gdb/clang-arm-result.json) порядок `-gdwarf-4` и `-gline-tables-only` менял фактический debug level. Full дал семь variable DIE, два formal_parameter DIE и однобайтный `_Bool`; line-вариант сохранил line tables и три FDE без variable/parameter DIE. Это измерение C compiler22.1.7. Оно требует проверки выходного артефакта, но не устанавливает универсальную последовательность флагов для LLVM23.

Если существующий compiler уже правильно отслеживает SSA values, переделывать его ради stack slots не требуется. Если такого механизма нет, устойчивые O0 slots — разумный старт. Они упрощают адресацию, сохраняя отдельные правила lifetime и visibility; debug slot не делает переменную volatile. DWARF различает scope и меняющиеся location ranges, поэтому наличие памяти не означает доступного исходного значения до инициализации. [42](https://dwarfstd.org/doc/DWARF4.pdf)

Список P1 следует [снимку языка](../../../inputs/gdb/second-steps/docs/language_spec.md): i8/i16/i32, u8/u16/u32 и bool, параметры, let/static. Проверяются исходные size/encoding, signedness и реальный storage; возможный SSA i1 не объявляет объект памяти однобитным. Для signed нужны отрицательные границы, для unsigned — старший бит и максимум; bool проверяется на false/true и принятом однобайтном layout. `DIBasicType` описывает исходный тип, не случайный контейнер IR. [33](https://llvm.org/docs/LangRef.html)

Повторный let должен иметь отдельный DeclarationId, даже при повторном использовании slot. Однако [языковой снимок](../../../inputs/gdb/second-steps/docs/language_spec.md) не выбирает однозначно binding x в `let x: i32 = x + 1;`. Поэтому прежнее предположение о видимости только после initializer нельзя выдавать за правило. G0 сохраняет semantic decision/test как условие; baseline shadowing использует независимые константы, nested scopes и исчезновение for-init после цикла.

`DW_AT_start_scope` и lexical ranges могут кодировать уже определённую видимость внутри блока. Они не выбирают языковую семантику и не гарантируют lookup конкретного GDB без теста. Нужны checkpoints до новой декларации, после инициализации и после выхода из вложенного блока, с различающими типами/значениями. Иначе чтение прежнего объекта может случайно выглядеть правильным. [42](https://dwarfstd.org/doc/DWARF4.pdf)

`DW_LANG_C99` стоит оставить кандидатом ограниченной scalar совместимости. GDB minimal для неподдержанных языков предоставляет ограниченные expressions; ни язык compilation unit, ни suffix не создаёт parser «луча». Saturating operators, `as`, builtins и другие собственные конструкции не входят в это обещание. Полная поддержка выражений — отдельная задача, не предусловие чтения проверенных скаляров. [59](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Unsupported-Languages.html)

В [списке keywords «луча»](../../../inputs/gdb/second-steps/docs/language_spec.md) имена `auto`/`long` не зарезервированы. Поэтому P1 проверяет их как local/global/function через реально работающую quoting, qualification или symbol API форму. GDB даёт средства symbol/scope inspection; их нужно использовать рядом с числом, чтобы одноимённый global не удовлетворял assertion о local. Переименование fixture ради прохода скрывает проблему совместимости. [62](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Symbols.html)

После register allocation параметр может перейти из входного регистра в slot, а регистр — получить другое значение. Frontend не назначает ему окончательный machine register; потерянное location должно стать недоступным, а не оставаться старой ссылкой. На обязательном O0 checkpoint поддержанный живой scalar обязан читаться; на неохваченном prologue PC допускается честная unavailable-диагностика. [40](https://llvm.org/docs/InstrRefDebugInfo.html)

## 4. Стек ARM и границы поддержки

Для чтения caller local отладчик сначала восстанавливает контекст caller, затем вычисляет его location. AADWARF32 редакции2025Q4, issue2026-01-23, требует `.debug_frame` от применимых producers relocatable files и задаёт CFA через call-site SP предыдущего кадра. Для выбранного Arm32 профиля host CFI является обязательным контрактом; таблица строк не заменяет сведения о SP/LR и сохранённых регистрах. [23](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/aadwarf32/aadwarf32.rst)

Существующая `.ARM.exidx` кажется удобной заменой, поскольку тоже относится к раскрутке. Но EHABI обслуживает runtime exception propagation и допускает CANTUNWIND; наличие записи ещё не даёт пригодного восстановления при debugger stop. Это разные назначения стандартов, не спор равноправных рекомендаций. Выбор — сохранить корректную host CFI, не подключать автоматически exception runtime только ради GDB. [25](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/ehabi32/ehabi32.rst)

Код ARMException точного LLVM23 тега принимает решения о Debug CFI отдельно от CantUnwind/personality. Он поддерживает выбранную архитектуру, но не доказывает включение нужного пути каждым набором flags. Проверка должна охватить emitted object, final linker retention и реальный caller context; ручные frontend offsets будут ненадёжной второй моделью будущего machine layout. [26](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/lib/CodeGen/AsmPrinter/ARMException.cpp)

В [C object control](../../../experiments/gdb/clang-arm-result.json) отключение runtime unwind tables сохранило `.debug_frame` с тремя FDE и без undefined runtime symbols; `-funwind-tables` добавил `__aeabi_unwind_cpp_pr0`. Это аргумент против автоматического флага и personality stubs, но не исполненный final link «луча». Все `.debug_*` контролей были non-allocatable; сохранение этого свойства и корректность адресов после линковки ещё проверяются отдельно.

AAPCS32 определяет alignment стека и сохранение регистров, оставляя frame-chain policy зависимой от платформы. Значит, один frame pointer недостаточен. Backend отвечает за фактические prologue/epilogue rules; приёмка сопоставляет их с disassembly и выполняет три функции, рекурсию, разные return paths, выбор caller и чтение его отличающихся locals. Уверенность повышает совпадение контекста и значений, не красивый список имён. [24](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/aapcs32/aapcs32.rst)

`finish` должен реально исполнить callee до возврата. MI `-exec-return` меняет контекст без исполнения inferior и не может подменять эту проверку. Аналогично успешный ordinary stack не принимает ISR/HardFault, exception frames, RTOS или FPU context switching. Начальная граница явно ограничена обычными O0 функциями; расширения получают собственные fixtures и критерии. [67](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Program-Execution.html)

## 5. Артефакты, запуск и подключение

Один build должен связывать исходники, final ELF, производный BIN, linker/startup и профиль target. GDB хранит symbols/DWARF на хосте; raw binary output от objcopy теряет symbols и relocations. Поэтому требовать DWARF внутри BIN неправильно. Пара ELF/BIN и hashes необходимы для происхождения сборки, но сами не подтверждают байты, исполняемые подключённым устройством. [5](https://llvm.org/docs/CommandGuide/llvm-objcopy.html)

D18 проверяет final ELF: `.debug_*` без SHF_ALLOC и в стороне от PT_LOAD, сохранённые symbols/CFI, необходимые load ranges и runtime dependencies. Одного NOLOAD недостаточно: LLD задаёт ему SHT_NOBITS, что не тождественно non-allocatable section. Object control не устанавливает конечные segment flags или отсутствие неожиданной зависимости после реального link. [6](https://lld.llvm.org/ELF/linker_script.html)

Адресные представления также различаются. AAELF32 задаёт младший бит Thumb function symbol value; instruction address нельзя сравнивать с ним без понимания назначения поля. Следует нормализовать конкретные виды PC/symbol comparisons, сохраняя исходное значение manifest. Слепое очищение бита во всех metadata полях может испортить корректную информацию. [21](https://github.com/ARM-software/abi-aa/blob/2025Q4/aaelf32/aaelf32.rst)

LMA означает загрузочное расположение содержимого, VMA — место использования/исполнения. Startup может копировать данные или код; изменяемая `.data` после запуска не обязана совпадать с initializer. Для image verification выбираются неизменяемые диапазоны нужной фазы, а при VMA≠LMA отдельно учитывается текущая исполняемая копия. Хеш файла хоста не отвечает на этот вопрос. [15](https://sourceware.org/binutils/docs/ld/Output-Section-LMA.html)

GDB документирует `compare-sections -r`, однако его успешный результат нельзя автоматически назвать побайтовым readback. Remote `qCRC` возвращает CRC32 заданного диапазона. Совпадение полезно для обнаружения несоответствий, но не сохраняет все байты и не является криптографической аттестацией. Проектный строгий D17 требует подтверждённого byte-readback; CRC-only остаётся явно пониженной гарантией без строгого PASS. [30](https://sourceware.org/gdb/current/onlinedocs/gdb.html/General-Query-Packets.html)

Прочитанный GDB `remote.c` выбирает непустые SEC_LOAD sections, при `-r` ограничивает их SEC_READONLY и сравнивает по LMA; remote verification использует CRC либо fallback. Поэтому evidence record хранит версии GDB/server, sections, address/length, LMA/VMA, halted state и `crc32|byte-readback|unknown`. Для строгого режима отдельно подтверждаются реальный read path и политика caches, trusted readonly memory и breakpoint shadows. Снимок кода не устанавливает поведение неизвестной установленной связки. [31](https://gnu.googlesource.com/binutils-gdb/+/d01e823438c7dc264d6885fbbfeace4d8955dcb7/gdb/remote.c)

Первичное сравнение предлагается делать до software breakpoints, способных менять инструкции. Отрицательный D17 должен обнаруживать контролируемое изменение проверяемого диапазона; недоступное чтение сохраняет `firmware identity unverified`. Это не повод автоматически перепрошивать attach target. Сам механизм breakpoints также зависит от ресурсов и памяти: hardware slots конечны, часть может потребоваться next/finish; ошибка вставки должна завершать конкретную проверку. [72](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Set-Breaks.html)

Cortex-M reset подготавливает больше, чем PC: initial MSP и reset entry берутся из vector table. PM0214 описывает эти core-level правила и VTOR. Следовательно, generic loader или debugger, только записавший PC, ещё не доказал готовность стека, таблицы векторов и runtime initialization; вход прямо в пользовательский main обходит проверяемый startup. [22](https://www.st.com/resource/en/programming_manual/pm0214-stm32-cortexm4-mcus-and-mpus-programming-manual-stmicroelectronics.pdf)

Именно для F407 [прочитан локальный RM0090 Rev17, June2018](../../../notes/hpr-gap-runtime-01.md): §2.4 pp69–70 и §9.2.1 pp289–290 задают BOOT alias, vector fetch по0/4 и software MEMRMP. Онлайн ST URL может отдавать другую редакцию; карточка фиксирует хеш исследованного PDF. Board wiring и текущие BOOT/MEMRMP/VTOR этим не измерены. Профиль должен устанавливать эти предпосылки на реальном стенде. [29](https://www.st.com/resource/en/reference_manual/dm00031020-stm32f405415-stm32f407417-stm32f427437-and-stm32f429439-advanced-armbased-32bit-mcus-stmicroelectronics.pdf)

| Профиль | Что должен установить | Что нельзя предположить |
|---|---|---|
| F407 flash launch | Probe/transport, разрешённый reset/halt, load, image comparison, штатный startup | Reset sequence из примера другого STM32 |
| RAM launch | Link/load ranges, stack/vector/entry и действия loader/startup | Универсальный reset после load |
| Attach | Host symbols, endpoint, допустимый halt, server hooks и identity assurance | Автоматические programming/reset/PC rewrite |
| QEMU | Точная machine/version, loader, stopped PC и достижение checkpoint | Полный reset только от generic loader |
| cLab | Проектный BIN/completion/checksum flow | Подтверждённый GDB endpoint |

Это проектная структура профилей, а конкретные команды остаются G0 результатом. OpenOCD прямо считает reset зависимым от системы, поэтому adapter/reset wiring проверяются для выбранной платы. Старые адреса RAM из [clab-probe](../../../inputs/gdb/second-steps/experiments/clab-probe/README.md) описывают конкретный linker/runtime и не являются defaults любой программы. [78](https://openocd.org/doc/html/Reset-Configuration.html)

Для attach недостаточно убрать load/reset из клиентского script. OpenOCD исполняет target events при соединении; default gdb-attach включает halt. D16 требует аудита server config/log и разрешённого влияния на CPU. Возможный запрет flash programming — дополнительная настройка подготовленного профиля, а не молчаливая мутация внешнего server. При target remote команда `run` отдельно не поддержана; reconnect и launch не должны смешиваться. [76](https://openocd.org/doc/html/CPU-Configuration.html) [82](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Connecting.html)

QEMU `-S` документирован как ожидание продолжения через GDB. Старый проектный сбой continue следует воспроизвести с правильным ожиданием async stop, не превращать в универсальный запрет. Generic loader определяет загрузку и установку PC при cpu-num, но не обещает все Cortex-M startup invariants. Двойная raw загрузка старого probe остаётся частным сценарием, требующим собственной проверки. [79](https://www.qemu.org/docs/master/system/gdb.html) [80](https://www.qemu.org/docs/master/system/generic-loader.html)

Netduinoplus2 моделирует F405RGT6; документация master описывает частичные RCC reset/enable и ограничения peripherals. Нулевой регистр в историческом опыте не означает полного отсутствия RCC во всех версиях. QEMU полезен для CPU/source проверки, но не принимает реальный probe, flash, GPIO, timing и физические лимиты F407. [81](https://www.qemu.org/docs/master/system/arm/stm32.html)

У [cLab](../../../inputs/gdb/second-steps/knowledge-base/itmo-clab-contract.md) другой способ выдачи результата: завершённая trace, checksum и сигнал завершения/reset. Интерактивный park fixture может быть удобен локально, но не выполняет этот контракт. Для общего алгоритма нужны отдельные оболочки проверки; endpoint GDB платформы остаётся неподтверждённым, а emulator execution не выдаётся за cLab session.

## 6. Проверка D01–D20 и решения для спецификации

Автоматизация должна принимать наблюдаемую остановку, а не успешную отправку команды. MI token коррелирует result record, тогда как async events обычно tokenless. `^done`/`^running` не означают достижения checkpoint. Предлагаемая модель хранит session/artifact/inferior/thread и execution generation; последнее — поле tooling для защиты от старых событий, а не дополнительное поле протокола. [64](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Output-Syntax.html) [65](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Result-Records.html)

PendingAction создаётся до отправки execution command, чтобы быстрый stop не потерялся. Первые execution actions сериализуются; повторные `*running` не завершают их, а stop принимается по актуальным reason, breakpoint/PC/function/source и контексту. Signal вместо ожидаемой точки и stale stop предыдущего запуска проваливают assertion. Async mode выбирается до run/attach и проверяется на поддержанном target. [66](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Async-Records.html) [85](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Asynchronous-and-non_002dstop-modes.html)

После resume старые frames/values инвалидируются; выбор caller заново определяет контекст его locals. Python Frame API прямо связывает валидность объекта с существованием соответствующего inferior frame. Если Python есть в принятом ARM GDB, typed events/frames удобны для runner; иначе MI parser должен полноценно читать records, а не извлекать число из human CLI regex. [70](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Frames-In-Python.html)

Пути и выражения передаются через разные encoders: executable запускается argv, MI command использует собственные параметры, C-string escaping и отделение options. D19 включает пробелы, Unicode, кавычки, backslashes и ведущий дефис. Эти cases проверяют runner как отдельный слой: корректный исходный span не защищает от загрузки другого файла из-за неверного command encoding. [68](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Input-Syntax.html)

Для server startup, connect, stop и shutdown задаются отдельные deadlines и общий предел сценария. stdout/stderr вычитываются постоянно: Java Process предупреждает о блокировке ограниченных pipe buffers. По timeout runner сохраняет последнюю стадию/события, отклоняет pending action и выполняет ограниченный teardown, вместо фиксированного sleep или вечного ожидания. [51](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/Process.html)

Cleanup различает собственные GDB/QEMU/OpenOCD и внешний server. ProcessHandle допускает reuse PID и асинхронное изменение состояния; descendants — snapshot, не атомарный контракт дерева. Поэтому kill по имени executable недопустим. D20 должен проверить сбой до connect, позднего потомка, зависший shutdown и сохранение чужого server; конкретный механизм выбирается для ОС. [52](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/ProcessHandle.html)

Чтение данных и событий GDB не требует доверять каждому project script. Auto-loading safe-path обозначает доверенные каталоги; политика runner должна задавать конкретные разрешённые scripts и отключать неявный запуск постороннего кода. Это часть воспроизводимого стенда: разные локальные настройки GDB не должны менять смысл контрольного сценария без отражения в журнале. [74](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Auto_002dloading-safe-path.html)

Статические инструменты дополняют, но не заменяют oracle. Verifier обнаруживает недопустимые metadata/descriptors, dwarfdump проверяет структуру DWARF, а debugify проверяет сохранение информации в своём synthetic/original режиме. Обычный synthetic check может пропускать modules с существующей DI; успешная проверка не доказывает ожидаемый source value. Для execution oracle связывает marker, фазу до/после инструкции, declaration, frame, тип и математически известное значение. [36](https://llvm.org/docs/HowToUpdateDebugInfo.html) [38](https://llvm.org/docs/CommandGuide/llvm-dwarfdump.html)

| Критерии R-DEBUG-1 | Следующее различающее доказательство | Статус интеграции |
|---|---|---|
| D01–D03 | Address/symbol/source breakpoints и continue на проверенном образе | NOT TESTED |
| D04–D06 | Step/next/finish с реальными callee/caller transitions | NOT TESTED |
| D07–D09 | Ordinary stack, recursion/return paths, ветви/циклы и machine step | NOT TESTED |
| D10 | Реальные frontend spans, origin transfer, Unicode/CRLF/EOF и remap | NOT TESTED; reference model отдельно выполнена |
| D11–D15 | Все scalars, caller values, RESULT=16, shadowing и location transitions | NOT TESTED; C metadata control отдельно выполнен |
| D16 | Attach без programming/reset/PC rewrite, включая server hooks | NOT TESTED |
| D17 | Подтверждённые byte-readback ranges, VMA/LMA, controlled mismatch | NOT TESTED; CRC-only не strict PASS |
| D18 | Final ELF/BIN, segment flags, linker retention и runtime dependencies | NOT TESTED; ARM objects исследованы |
| D19–D20 | Negative responses, stale events, deadlines, logs и owned cleanup | NOT TESTED |

Приоритет реализации: найти compiler/build и закрыть G0; затем доказать P0 на одном точном launch profile; после этого принять P1 со всеми scalar/type/scope assertions. Если поддержанная живая переменная недоступна на обязательном O0 checkpoint, full не принят. Открыты initializer binding, работоспособность выбранного C-profile с исходными именами, actual LLVM23 parser/binding, конечный link и board flow. Подробный runner-контракт дан в [досье05](../../../gdb-integration/05-gdb-state-and-runner.md), приёмка — в [досье06](../../../gdb-integration/06-toolchain-and-acceptance.md).

Итог каждого будущего сценария хранит spec revision/D-ID, target/profile, пути/версии tools, source/build/ELF/BIN identity, выбранные ranges/method, argv, последние result/async records, stop reason/PC/frame, expected/actual и cleanup outcome. Так можно различить дефект source mapping, чужую firmware, неверный startup, CFI или потерянное уведомление. До появления execution evidence работа даёт обоснованную архитектуру и воспроизводимый план проверки, сохраняя pending статус реализации.

## Sources

[5] [llvm-objcopy](https://llvm.org/docs/CommandGuide/llvm-objcopy.html)

[6] [LLD linker scripts](https://lld.llvm.org/ELF/linker_script.html)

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

[62] [GDB symbols/scopes](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Symbols.html)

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

[78] [OpenOCD reset configuration](https://openocd.org/doc/html/Reset-Configuration.html)

[79] [QEMU GDB](https://www.qemu.org/docs/master/system/gdb.html)

[80] [QEMU generic loader](https://www.qemu.org/docs/master/system/generic-loader.html)

[81] [QEMU STM32 models](https://www.qemu.org/docs/master/system/arm/stm32.html)

[82] [GDB remote connections](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Connecting.html)

[85] [GDB MI async/non-stop](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Asynchronous-and-non_002dstop-modes.html)
