# Отладка «луча» через GDB: архитектура проверяемого P0/P1

Для R-DEBUG-1 рекомендую стандартную цепочку Kotlin/ANTLR → LLVM debug metadata → ELF с DWARF → ARM-совместимый GDB → профильный remote server. Собственный протокол отладочных значений и специальный runtime для первой версии не требуются. Главная задача — сохранить связь между исходной декларацией, исполняемым образом и текущим остановленным кадром. LLVM уже предоставляет описание исходных объектов и их locations; окончательное физическое размещение определяет backend. [32](https://llvm.org/docs/SourceLevelDebugging.html)

Исследование начато 2026-10-29 и продолжено 2026-11-10. Приведённые ниже локальные измерения относятся к сохранённым контрольным опытам 29 октября. Они не являются новой проверкой установленной среды и не подтверждают работу компилятора «луча». Подробные материалы, первичные ссылки и команды собраны в [исследовательском пакете](../../../gdb-integration/README.md) и [контрольных опытах](../../../experiments/gdb/README.md).

## 1. Готовность проекта и совместимость инструментов

GDB на хосте читает символы и отладочную информацию, а remote server предоставляет доступ к исполнению и памяти устройства. Для физического STM32 эту роль может выполнять OpenOCD; клиент GDB должен поддерживать целевой процессор. Поэтому наличие любого `gdb.exe` недостаточно: проверяются ARM architecture, чтение final ELF, команды исполнения и используемые expressions. Версия программы и её фактические возможности — разные поля проверки. [75](https://openocd.org/doc/html/GDB-and-OpenOCD.html)

На исследованном `main` исходники компилятора не найдены. Роли SourceManager, semantic scopes, LLVM emitter и DebugSession описывают предлагаемую архитектуру, а не существующие Kotlin-классы. Первый этап G0 должен установить местонахождение реального compiler/build и его интерфейс к LLVM. Создание JNI только ради повторения C++ tutorial неоправданно: DIBuilder удобен для уже существующей native-интеграции, но metadata также можно передавать через проверенный текстовый IR или доступный binding. [44](https://llvm.org/doxygen/classllvm_1_1DIBuilder.html)

Для LLVM23 документально подтверждена минимальная поверхность: точный `llvmorg-23.1.0` header содержит создание описателей параметров/локальных переменных и вставку declare/value records. Это поддерживает выбранное направление, но не доказывает, что нужные функции экспортированы будущим Kotlin binding. G0 должен пропустить минимальный пример через фактический parser/verifier и backend; наличие имени API в header не заменяет этот опыт. [27](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/include/llvm-c/DebugInfo.h)

В сохранённом PATH-аудите найдены Clang22.1.7 и native GDB17.2. Clang действительно создал ARM objects, несмотря на x86 host target. GDB не принял `set architecture arm`, хотя общий batch-процесс завершился с кодом0 после следующей успешной команды. Следовательно, G0 должен проверять ответ каждой обязательной операции и итоговую capability, а не только наличие executable или exit code. Результаты доступны в [JSON аудита](../../../experiments/gdb/tool-capabilities-result.json).

Предлагаемые уровни поддержки следует принимать последовательно. P0 обеспечивает source/address breakpoints, шаги и обычный стек; P1 добавляет живые скаляры, параметры, static и scopes. Агрегаты, оптимизированные значения, ISR/HardFault и RTOS требуют собственной приёмки. Ограниченный первоначальный профиль разумен: LLVM tutorial тоже начинает с неагрессивного codegen, но его пример не определяет ABI и типы «луча». [37](https://llvm.org/docs/tutorial/MyFirstLanguageFrontend/LangImpl09.html)

## 2. Координаты, пути и происхождение кода

Исходная координата должна обозначать конкретный текст, а не индекс с неявной единицей измерения. Современный ANTLR CodePointCharStream индексирует Unicode code points. Kotlin `Char` представляет UTF-16 unit, поэтому символ вне BMP занимает две позиции String. UTF-8 span использует байты. Эти три числа могут различаться уже на одном emoji перед оператором. [53](https://www.antlr.org/api/Java/org/antlr/v4/runtime/CodePointCharStream.html) [56](https://kotlinlang.org/docs/characters.html)

Рекомендую один SourceManager, который сохраняет исходные bytes и явно переводит индексы фактического CharStream в `SourceSpan(fileId, beginByte, endByte)`. Конец span полуоткрытый; ANTLR Token.stopIndex указывает последний символ токена, а необязательные индексы могут отсутствовать. EOF, synthetic token и восстановление parser должны иметь отдельные правила, чтобы `-1` или позиция конца файла не превратились в ложную строку программы. [54](https://www.antlr.org/api/Java/org/antlr/v4/runtime/Token.html)

Выбор modern CharStreams важен и для декодирования: API поддерживает non-BMP текст и явную обработку ошибок. Следует закрепить допустимую кодировку и реакцию на malformed input, затем строить mapping один раз. После этого нельзя незаметно менять переводы строк или отступы. Например, Kotlin `trimIndent`/`trimMargin` создают изменённый текст; координаты первоначального файла уже не описывают его. [55](https://www.antlr.org/api/Java/org/antlr/v4/runtime/CharStreams.html) [57](https://kotlinlang.org/docs/strings.html)

Контрольная Python-модель на кириллице, emoji и CRLF дала для `let` code-point index18, UTF-16 index19 и UTF-8 byte31; строка2. Для `return` получены соответственно35,36 и48; строка3. Это проверка арифметики reference model, а не ANTLR/Kotlin исполнения. Будущий D10 должен сравнить настоящие tokens со заранее заданными байтовыми диапазонами, включая пустой файл, EOF и последнюю строку без newline. [Результат модели](../../../experiments/gdb/source-coordinates-result.json).

Происхождение передаётся через AST/HIR/lowering вместе с вычислениями: condition, call, assignment, return и runtime check сохраняют объяснимую связь с исходным оператором. LLVM `DILocation` требует допустимого scope. Поэтому координата без корректного subprogram/lexical context недостаточна. Синтетическим действиям нельзя назначать случайную соседнюю строку только ради непустой metadata; политика source stepping должна отдельно определять пользовательские checkpoints и служебные инструкции. [33](https://llvm.org/docs/LangRef.html)

Пути также входят в контракт. GDB ищет записанные файлы и поддерживает prefix substitution, но remap только находит текст: он не доказывает совпадение содержимого со сборкой. Manifest должен хранить исходные hashes и логические пути; D10 проверяет перенос дерева, пробелы, одинаковые basename в разных каталогах и заменённый файл. Корректная строка чужой версии исходника всё равно делает отладку недостоверной. [58](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Source-Path.html)

## 3. LLVM, DWARF и значения переменных

DWARF описывает исходные сущности, а debug records связывают их с IR. Требуются compile unit/file, subprogram, исходные типы, lexical scopes, параметры/локальные объекты и instruction locations. Эти данные не определяют заранее конечный регистр или стековый offset: backend меняет размещение при instruction selection и register allocation. Следовательно, frontend отвечает за смысл объекта, backend — за правдивую machine location. [32](https://llvm.org/docs/SourceLevelDebugging.html)

Минимальный emitter должен соответствовать точной LLVM-версии. В документации23.1 declare/value records описаны отдельно от legacy intrinsics; смешивать эти модели внутри module нельзя. Declare получает адрес хранения, value — само значение. Для первоначального O0 сложный assignment tracking необязателен, если выбранный путь действительно описывает актуальные значения. Текстовый пример из current web documentation не следует считать универсальной грамматикой выбранного parser. [28](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/docs/SourceLevelDebugging.md)

Два режима должны определяться результатом. Clang line-tables-only допускает function/file/line stack traces без locals и parameters. Поэтому отсутствие variable DIE ожидаемо, а отсутствие полного subprogram DIE само по себе не отвергает P0: имена могут поступать из symbols, стек — из CFI. Для P1 нужны дополнительные descriptors и работающие locations; переименование режима в full ничего не доказывает. [41](https://clang.llvm.org/docs/UsersManual.html)

Контроль Clang22 обнаружил практический риск: порядок `-gdwarf-4` и `-gline-tables-only` менял фактический emission. В полном режиме readelf увидел семь variable DIE, два formal_parameter DIE и однобайтный `_Bool`; line-вариант сохранил line tables и три FDE без этих variable/parameter descriptors. Это наблюдение C-компилятора, не спецификация «луча». Профиль обязан проверять полученный IR/object и затем final ELF. [Данные опыта](../../../experiments/gdb/clang-arm-result.json).

Для P1 предлагаю стабильные O0 stack slots там, где compiler ещё не умеет полноценно сопровождать SSA values. Это упрощает диагностику, но не превращает переменные в volatile. Отдельный DeclarationId связывает uses с декларацией; имя остаётся пользовательским именем. DWARF различает область видимости и location, включая диапазоны меняющегося хранения, поэтому один slot не гарантирует достоверность до инициализации или после выхода из scope. [42](https://dwarfstd.org/doc/DWARF4.pdf)

Шесть целочисленных типов `i8/i16/i32/u8/u16/u32` и bool проверяются по исходному размеру, encoding и фактическому storage. Для signed нужны отрицательные значения и границы; для unsigned — старший бит и максимум; для bool — false/true и реальный размер объекта. `DIBasicType` описывает исходный тип, который нельзя автоматически отождествлять с SSA representation. Значение caller и одноимённого global должны различаться в fixture, иначе ошибочный lookup может случайно пройти тест. [33](https://llvm.org/docs/LangRef.html)

Shadowing требует независимых объектов и областей. Снимок языка разрешает повторный let, но не определяет однозначно binding `x` внутри `let x: i32 = x + 1;`. Это открытый semantic prerequisite, а не свобода debug emitter. Базовый тест использует разные константные initializers; затем проверяет вложенный блок и выход for-init из scope. `DW_AT_start_scope` или проверенные lexical ranges могут кодировать установленное правило, но сами его не выбирают. [42](https://dwarfstd.org/doc/DWARF4.pdf)

Кандидат `DW_LANG_C99` полезен только как ограниченный scalar compatibility profile. Реестр языкового кода не создаёт parser «луча», а fallback GDB minimal имеет ограниченные expressions. Особенно нужны допустимые имена «луча» `auto` и `long`, конфликтующие с C parser: проверяется рабочая quoting/qualified/API форма, а не переименовывается fixture. Saturating operations, `as` и builtins не входят в обещание C-профиля. [49](https://dwarfstd.org/languages.html) [59](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Unsupported-Languages.html)

## 4. Стек ARM и границы поддержки

Для вывода caller GDB должен восстановить его machine context, затем вычислить locations в этом контексте. Line table говорит, какой текст связан с PC, но не описывает сохранённые SP/LR и registers. Для выбранного Arm32 ABI требуется host `.debug_frame`; датированная AADWARF32 2025Q4, issue2026-01-23 устанавливает эту обязанность для producers и определяет CFA относительно caller call-site SP. [23](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/aadwarf32/aadwarf32.rst)

Следствие для реализации — оставить CFI штатному LLVM ARM backend. Он знает фактический пролог, изменения стека и сохранённые registers. Frontend должен сообщать исходные scopes и объекты, не вычислять будущие offsets по предполагаемому `push`. Сам факт frame pointer либо секции unwind не подтверждает работу `bt` и caller locals. Нужны FDE ranges финального образа и динамический тест с различающими значениями кадров. [23](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/aadwarf32/aadwarf32.rst)

Существующая runtime EHABI информация не заменяет этот debugger-контракт. Контроль Clang22 сохранил `.debug_frame` без undefined runtime symbols при отключённых runtime unwind tables; добавление `-funwind-tables` создало undefined `__aeabi_unwind_cpp_pr0`. Следовательно, автоматическое включение этого флага ради GDB может добавить ненужную зависимость. Решение — проверить точный backend и final link, а не добавлять заглушку personality с подходящим именем. [Сохранённые команды и объекты](../../../experiments/gdb/README.md).

Полезный первоначальный fixture — три обычные функции, затем рекурсия и несколько return paths. Внутри innermost function выбирается caller и проверяются его parameter/local; после возврата проверяется итог алгоритма. Это сильнее красивого списка имён: неправильная CFI может выглядеть убедительно до чтения значений. `finish` должен исполнять выход функции; MI `-exec-return` принудительно меняет контекст без исполнения и не годится как замена тесту. [67](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Program-Execution.html)

Пролог и эпилог требуют честных границ поддержки. До сохранения параметра в slot он может находиться во входном регистре; после spill прежний регистр уже не является его location. На обязательном source checkpoint живой P1 scalar должен читаться, а на неподдержанном промежуточном PC допустима явная unavailable-диагностика. Вывод о работоспособности обычных функций не переносится на exception frames, interrupt handlers или RTOS context switching. [42](https://dwarfstd.org/doc/DWARF4.pdf)

## 5. Артефакты, запуск и подключение

Парный ELF нужен на хосте, BIN — для загрузчика, принимающего raw image. `llvm-objcopy` при binary output удаляет symbols и relocations; требовать DWARF внутри такого BIN бессмысленно. Пара должна происходить из одной финальной линковки, сопровождаться hashes, target profile, linker/startup provenance и map. Проверять нужно final ELF, поскольку успешный relocatable object ещё не определяет конечные адреса firmware. [5](https://llvm.org/docs/CommandGuide/llvm-objcopy.html)

Debug sections должны остаться незагружаемыми: проверяются flags и отсутствие в PT_LOAD, а не только имя `.debug_*`. `NOLOAD` и отсутствие SHF_ALLOC имеют различный смысл; LLD документирует NOLOAD как SHT_NOBITS. Аналогично Thumb symbol value и адрес инструкции различаются младшим битом по AAELF32. Нормализация нужна для конкретного вида сравнения, а не как слепая операция над каждым адресом. [6](https://lld.llvm.org/ELF/linker_script.html) [21](https://github.com/ARM-software/abi-aa/blob/2025Q4/aaelf32/aaelf32.rst)

Загрузка symbols командой `file` не программирует устройство и не подтверждает исполняемый образ. Target identity проверяется отдельно до software breakpoints, которые могут менять код. В прочитанном pinned GDB source `compare-sections` выбирает loadable секции, для `-r` readonly, пропускает пустые и сравнивает по LMA. Если исполняемый VMA отличается, проверка загрузочного расположения не подтверждает текущую копию кода автоматически. [73](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Files.html) [31](https://gnu.googlesource.com/binutils-gdb/+/d01e823438c7dc264d6885fbbfeace4d8955dcb7/gdb/remote.c)

Также compare-sections может использовать удалённый `qCRC`, возвращающий CRC32 диапазона. Это полезное обнаружение несовпадения, но не полный byte capture и не криптографическая аттестация. Evidence record должен хранить mode, адреса/длины, LMA/VMA mapping и момент проверки. Строгий D17 требует подтверждённого byte-readback применимых неизменяемых диапазонов, реального чтения и явной cache/shadow/mapping policy выбранного сервера. CRC-only сохраняется как пониженная гарантия и не получает строгий PASS. При недоступном сравнении сохраняется identity unverified; host ELF hash не закрывает D17. [30](https://sourceware.org/gdb/current/onlinedocs/gdb.html/General-Query-Packets.html)

STM32F407 требует профильного startup. Проверенный локальный RM0090 Rev17, June2018, §§2.4/9.2.1, pp69–70/289–290 описывает boot alias и MEMRMP: начальный стек и reset entry читаются через адреса0/4, а remap зависит от BOOT и software state. Это не эквивалент присваивания PC. RAM profile должен установить, кто подготовил stack/vector state и как достигается штатная инициализация; фактическую разводку платы чтение manual не определяет. Онлайн ST URL может отдавать другую редакцию, поэтому происхождение локального PDF зафиксировано в карточке. [29](https://www.st.com/resource/en/reference_manual/dm00031020-stm32f405415-stm32f407417-stm32f427437-and-stm32f429439-advanced-armbased-32bit-mcus-stmicroelectronics.pdf)

Flash launch, RAM launch и attach должны иметь разные разрешённые действия. Attach не должен скрыто программировать или reset устройство ради получения красивого результата. Remote/extended-remote различаются; в обычном remote `run` не поддерживается. Профиль задаёт server, transport, connect/halt policy и журналируемую последовательность; G0 проверяет её на конкретном стенде. Смена symbols и загрузка target не объединяются одной недифференцированной командой «запустить». [82](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Connecting.html)

QEMU полезен для CPU/source smoke, но не заменяет F407. Документация описывает `-S` как нормальный stopped start, поэтому старый локальный сбой continue требует воспроизведения и проверки runner. Модель netduinoplus2 соответствует F405RGT6, с частичной поддержкой RCC и ограничениями peripherals. Историческое «RCC отсутствует» нельзя переносить на любую версию; emulator success не принимает flash/probe, физические лимиты точек или реальные тайминги. [79](https://www.qemu.org/docs/master/system/gdb.html) [81](https://www.qemu.org/docs/master/system/arm/stm32.html)

У cLab отдельный проектный контракт: сохранённый [снимок](../../../inputs/gdb/second-steps/knowledge-base/itmo-clab-contract.md) описывает завершающуюся трассу, checksum и сигнал завершения/reset. Бесконечная остановка fixture, полезная локальному GDB, не выполняет этот сценарий. Поэтому алгоритм может иметь разные проверочные оболочки; наличие удалённого GDB endpoint у cLab пока не подтверждено. Проектные RAM адреса из старого probe также не превращаются в defaults любого нового linker profile.

Runner завершает цепочку достоверности. MI result token связывает ответ с командой, но async stop обычно tokenless. Нужны session/inferior/thread и execution generation; pending action регистрируется до отправки команды, старые frames/values инвалидируются после resume. Успех означает ожидаемый stop reason, breakpoint/PC, актуальный frame и source marker. Повторные `*running` и посторонние notifications не должны засчитываться как завершение шага. [64](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Output-Syntax.html) [66](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Async-Records.html)

## 6. Проверка D01–D20 и решения для спецификации

Доказательства наращиваются по уровням: реальные frontend spans; parser/verifier metadata; final ELF; offline ARM GDB; QEMU; STM32. `llvm-dwarfdump --verify` проверяет структурные связи и диапазоны, но не знает ожидаемого значения пользовательской переменной. Поэтому нужен независимый fixture oracle, связывающий marker, declaration, frame, type и value. Наличие sections либо нулевой exit code остаётся вспомогательным наблюдением. [38](https://llvm.org/docs/CommandGuide/llvm-dwarfdump.html)

| Критерии | Следующее необходимое доказательство | Текущий статус интеграции |
|---|---|---|
| D01–D03 | Address/symbol/source breakpoints, continue и ожидаемый stop на проверенном образе | NOT TESTED |
| D04–D06 | Step/next/finish с фактическим входом/выходом и caller context | NOT TESTED |
| D07–D09 | Ordinary stack, ветви/циклы и instruction steps | NOT TESTED |
| D10 | Настоящий ANTLR/Kotlin frontend, Unicode/CRLF/EOF и перенесённые пути | NOT TESTED; reference model выполнен |
| D11–D15 | Scalar layouts/values, caller, RESULT=16, shadowing и location transitions | NOT TESTED; C metadata control выполнен |
| D16 | Attach transcript и отсутствие programming/reset в полном flow | NOT TESTED |
| D17 | Режим и диапазоны сравнения target, controlled mismatch и LMA/VMA | NOT TESTED |
| D18 | Final ELF/BIN, segments, linker retention, runtime dependencies | NOT TESTED; ARM objects исследованы |
| D19–D20 | Negative cases, deadlines, stale events, logs и cleanup собственных процессов | NOT TESTED |

Сейчас ни один D-ID не получает PASS интеграции «луча». Проверенные результаты сохраняются отдельно: reference model координат, capabilities существующих executable и шесть C/Clang22 ARM object configurations. Нет final firmware ELF «луча», ARM GDB execution, QEMU или STM32 session. Исследование обосновывает выбор механизмов и обязательные эксперименты; незакрытые зависимости нельзя компенсировать количеством ссылок. [Контрольный журнал](../../../experiments/gdb/README.md).

Для спеки приоритетны пять решений: единые исходные spans и hashes; version-pinned LLVM emitter с ограниченным O0 scalar profile; обязательная корректная host CFI; раздельные startup/identity profiles; runner с проверяемыми execution states. Открыты semantic initializer binding, реальная совместимость C99-профиля с именами и scopes, exact LLVM23 parser/binding и конкретный hardware flow. После появления compiler сначала закрывается G0, затем P0 и P1; агрегаты и exception contexts получают отдельную работу. Уверенность в архитектурном разделении высокая, в непроверенных конкретных рецептах — ограниченная.

## Sources

[5] [llvm-objcopy](https://llvm.org/docs/CommandGuide/llvm-objcopy.html)

[6] [LLD linker scripts](https://lld.llvm.org/ELF/linker_script.html)

[21] [AAELF32 2025Q4](https://github.com/ARM-software/abi-aa/blob/2025Q4/aaelf32/aaelf32.rst)

[23] [AADWARF32 2025Q4](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/aadwarf32/aadwarf32.rst)

[27] [LLVM23.1 DebugInfo C API](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/include/llvm-c/DebugInfo.h)

[28] [LLVM23.1 SourceLevelDebugging](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/docs/SourceLevelDebugging.md)

[29] [ST RM0090, source family; examined local Rev17](https://www.st.com/resource/en/reference_manual/dm00031020-stm32f405415-stm32f407417-stm32f427437-and-stm32f429439-advanced-armbased-32bit-mcus-stmicroelectronics.pdf)

[30] [GDB remote query packets: qCRC](https://sourceware.org/gdb/current/onlinedocs/gdb.html/General-Query-Packets.html)

[31] [Pinned GDB remote.c](https://gnu.googlesource.com/binutils-gdb/+/d01e823438c7dc264d6885fbbfeace4d8955dcb7/gdb/remote.c)

[32] [LLVM source debugging](https://llvm.org/docs/SourceLevelDebugging.html)

[33] [LLVM Language Reference](https://llvm.org/docs/LangRef.html)

[37] [Kaleidoscope: adding debug information](https://llvm.org/docs/tutorial/MyFirstLanguageFrontend/LangImpl09.html)

[38] [llvm-dwarfdump](https://llvm.org/docs/CommandGuide/llvm-dwarfdump.html)

[41] [Clang debug modes](https://clang.llvm.org/docs/UsersManual.html)

[42] [DWARF4](https://dwarfstd.org/doc/DWARF4.pdf)

[44] [LLVM DIBuilder](https://llvm.org/doxygen/classllvm_1_1DIBuilder.html)

[49] [DWARF language codes](https://dwarfstd.org/languages.html)

[53] [ANTLR CodePointCharStream](https://www.antlr.org/api/Java/org/antlr/v4/runtime/CodePointCharStream.html)

[54] [ANTLR Token API](https://www.antlr.org/api/Java/org/antlr/v4/runtime/Token.html)

[55] [ANTLR CharStreams](https://www.antlr.org/api/Java/org/antlr/v4/runtime/CharStreams.html)

[56] [Kotlin characters](https://kotlinlang.org/docs/characters.html)

[57] [Kotlin strings](https://kotlinlang.org/docs/strings.html)

[58] [GDB source paths](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Source-Path.html)

[59] [GDB unsupported languages](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Unsupported-Languages.html)

[64] [GDB/MI output syntax](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Output-Syntax.html)

[66] [GDB/MI async records](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Async-Records.html)

[67] [GDB/MI execution](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Program-Execution.html)

[73] [GDB host file commands](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Files.html)

[75] [OpenOCD GDB integration](https://openocd.org/doc/html/GDB-and-OpenOCD.html)

[79] [QEMU GDB usage](https://www.qemu.org/docs/master/system/gdb.html)

[81] [QEMU STM32 machines](https://www.qemu.org/docs/master/system/arm/stm32.html)

[82] [GDB remote connections](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Connecting.html)
