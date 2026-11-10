# R-DEBUG-1: Интеграция GDB в систему компиляции языка «луч» для STM32

Дата: 2026-10-29. Статус: проект спецификации для реализации и согласования. Ветка подготовки: `specs/gdb-integration`, база `main` (`7159d192c4d4b54629eea8a2e118686bb305eaae`). Реализация компилятора, отладочного запуска и аппаратная приёмка в этой задаче не выполняются.

Исследовательское обоснование: [досье R-DEBUG-1](../research/gdb-integration/README.md), [реестр первичных источников](../research/gdb-integration/source-registry.md), [контрольные эксперименты](../research/experiments/gdb/README.md). Результаты C/Clang22 и reference model не присваивают PASS реализации «луча».

## 1. Проблема, источники и применимость

Пользователю требуется отлаживать исходные `.luch` штатным ARM-совместимым GDB: точки по строкам, шаги, обычный стек вызовов, параметры и переменные. Система должна сохранять соответствие исходников, машинного кода и символов по всей сборке Kotlin/ANTLR4 → LLVM IR → объект → ELF → BIN.

Основания:

- [Входная спецификация пользователя, версия 1.0](../research/inputs/gdb/original-debug-spec.md), рассмотрена как документ требований, не команда немедленно реализовать компилятор.
- [Контекст языка и платформы из second-steps](../research/inputs/gdb/README.md), включая точные копии `docs/language_spec.md`, `docs/hardware.md`, `docs/toolchain.md`, `docs/requirements.md` и результаты исследования cLab. Коммит и SHA-256 зафиксированы в manifest.
- [Исследование GDB/STM32](../research/notes/gdb-stm32-luch-2026-10-29.md), [анализ входного документа и первичных источников](../research/notes/gdb-integration-review-2026-10-29.md).

В main на момент подготовки нет найденных `.kt`, `.g4`, `.ll` и сборки компилятора. Наличие работоспособного ELF из входного документа — предпосылка будущей реализации. Нельзя считать существующими предложенные ниже Kotlin-компоненты, CLI или тестовую инфраструктуру. Нормативные документы в `docs/` не редактируются; снимки другой ветки задают целевой контекст и должны быть сопоставлены с актуальными требованиями при реализации. Их нестабильные номера пунктов не используются как постоянные идентификаторы.

## 2. Цель и уровни поддержки

| Уровень | Обязательный результат |
|---|---|
| G0: готовность интеграции | Найдены реальный compiler/backend/build, подтверждены исполняемый ELF, target/ABI, профиль загрузки, версии и команды; карта изменений привязана к существующим файлам |
| P0: строки и выполнение | Breakpoint по адресу, символу, `файл:строка`; continue, step, next, stepi, nexti, finish; обычный backtrace с тремя функциями; корректные source paths |
| P1: значения | Всё P0; параметры, let и static для i8/i16/i32/u8/u16/u32/bool; видимость, shadowing, чтение значения в текущем и caller frame |
| P2: дальнейшие расширения | enum, массивы, struct, str, const как debug values, pretty-printers, дополнительные языковые выражения; самостоятельная спецификация и приёмка |

Полная обязательная реализация по R-DEBUG-1 — P0 и P1 после G0. Запрос full нельзя молча реализовать как P0. Ограничение P1 скалярами не отменяет существования остальных типов языка: они остаются работоспособными в программе, но их отладочное представление имеет статус unsupported, а не вымышленное целое.

Граница стека — обычные функции одного контекста исполнения. Пересечение ISR/HardFault, аппаратного exception frame, переключения MSP/PSP и RTOS, inline frames и корректность всех оптимизированных преобразований требуют отдельной приёмки. Разработку собственного GDB server, SWD/JTAG-драйвера, IDE и полноценного парсера выражений «луч» данная работа не включает.

## 3. Условия G0 и фактические места изменений

Перед изменением compiler составить `research/notes/gdb-implementation-map.md`: фактический путь каждого компонента, команда сборки, владелец source positions, symbol naming, target triple/data layout, startup и linker script. Если compiler отсутствует, зафиксировать блокирующую зависимость от его предоставления; не создавать второй compiler только для отладки.

| Область | Изменение при реализации | Где искать или размещать |
|---|---|---|
| Координаты | Единый SourceManager и SourceSpan | Существующие Kotlin lexer/parser/diagnostics; при отсутствии — dependency G0 |
| Семантика и lowering | DeclarationId, scope, source origin | Существующие AST/HIR/IR modules |
| Debug emission | DI nodes и debug records | Существующий LLVM emitter; изолированный DebugInfoEmitter рядом с ним |
| Инструменты и артефакты | Режимы debug, ELF/BIN, build manifest | Существующий build driver и вызовы llc/clang/ld.lld/objcopy |
| Запуск | Независимые launch/attach, управление процессами | Существующая tooling; при отсутствии `tools/debug/` |
| Проверки | Fixtures, expectations, проверки ELF и GDB | Существующий test framework; при отсутствии `tests/debug/`, `examples/debug/` |
| Инструкция | Профили и воспроизводимые команды | `research/guides/gdb-debugging.md`, поскольку `docs/` доступен агенту только для чтения |

Цель из контекста: STM32F407VGT6, Cortex-M4F, little-endian Thumb; machine/QEMU — netduinoplus2 (STM32F405). Наличие FPU не требует изменения float ABI существующего рантайма. Совпадение target triple, data layout, calling convention, stack alignment и ABI с runtime проверяется, а не назначается по предположению.

Заявленные проектом версии: LLVM tools 23.1, QEMU 11.1, OpenOCD 0.12, GDB 18.1, Kotlin 2.4. Это непротестированная входная матрица. G0 записывает реально доступные версии и сборочные опции в `toolchain-report.json`; в том числе подтверждает ARM target у GDB, debug-record syntax у LLVM и поддержку нужного DWARF у GDB. Имя `gdb.exe` само по себе не доказывает поддержку ARM. Нельзя заявлять совместимость только по документации current/master.

G0 различает опубликованный релиз, установленную сборку и проверенную совместимость. Исследование подтвердило публикацию заявленных release lines, но локально обнаружило Clang22.1.7 и native GDB17.2 без ARM target. В контроле ошибка `set architecture arm` сосуществовала с итоговым exit0; поэтому требуются assertions по результату конкретного capability probe, а не один exit code. См. [матрицу совместимости и приёмки](../research/gdb-integration/06-toolchain-and-acceptance.md).

## 4. Архитектура и границы ответственности

```text
immutable source + parser tokens
    → AST/HIR (SourceSpan, DeclarationId, lexical scope)
    → LLVM IR (semantic code + debug metadata/records)
    → LLVM backend (register allocation, stack layout, debug locations/unwind)
    → ld.lld → program.elf ── objcopy ──→ program.bin
                    ↓
               GDB on host ── remote protocol ── OpenOCD/probe/SWD ── STM32
                    └──────── remote protocol ── QEMU gdbstub
```

Один владелец метаданных — LLVM debug emitter. Kotlin frontend описывает смысл, scope, source origin и адрес/SSA value; LLVM backend определяет конечные регистры, стек и диапазоны. Адреса инструкций после линковки не вычисляются вручную. DWARF не восстанавливается обратным анализом assembly. Существующие LLVM bindings или текстовый IR emitter переиспользуются; DIBuilder нужен при уже используемом native API, но не вводится JNI-зависимость только ради tutorial.

SourceManager не зависит от LLVM/GDB. DebugInfoEmitter получает проверенный семантический контекст и типы; управление OpenOCD/GDB живёт в host tools. При отключённой debug info emitter может быть пустой реализацией с тем же интерфейсом; отсутствие debug info не меняет правила типизации и выполнения.

## 5. Модель координат и происхождения

`SourceFileId` идентифицирует immutable UTF-8 buffer, исходный путь, нормализованный логический путь и таблицу начал строк. `SourceSpan(fileId, beginByte, endByte)` — полуоткрытый диапазон байтов, `0 ≤ begin ≤ end ≤ byteLength`. Диагностика и debug emitter используют один SourceManager.

ANTLR start/stop index нельзя считать байтовыми координатами: CodePointCharStream использует Unicode code points, а Kotlin String — UTF-16 units. При загрузке файла строится проверяемое преобразование индексов фактически выбранного CharStream в UTF-8 byte offsets. Включительный stop token переводится в исключительный end корректно для EOF и synthetic tokens. Невалидный UTF-8 обрабатывается по существующей политике frontend; замена байтов после расчёта spans запрещена. Основание: [ANTLR CodePointCharStream](https://www.antlr.org/api/Java/org/antlr/v4/runtime/CodePointCharStream.html).

DWARF line начинается с 1; CRLF считается одним переводом строки. Для первой реализации column=0, чтобы не выдавать UTF-16 или code-point column за байтовую. В тестах обязательны кириллица и символ вне BMP в комментарии/строке перед исполняемым оператором, CRLF и последняя строка без перевода.

SourceSpan/Origin сохраняется у функций, параметров, local/static declarations, присваиваний, вызовов, условий, циклов, return и runtime-check origins. Каждый исполняемый source statement имеет позицию основного токена; call site и тело callee различаются. У цикла выделяются условие, тело и update, если это разные позиции исходника.

Порождаемый lowering-код получает исходный origin, когда он объясняет действие: например, проверка границ относится к индексации. Prologue/epilogue, служебные копии, startup и синтетические переходы не приписываются случайной пользовательской строке. Отсутствие пользовательского origin допустимо явно, а не через копирование последнего location из mutable builder.

Не создавать nop/bkpt/вызовы runtime ради каждой строки. Пустые строки и комментарии не получают исполняемые адреса. При переносе breakpoint GDB на соседний statement тест фиксирует фактически выбранные файл/строку/PC.

Каждый lowering/pass объявляет, как сохраняет origins и DeclarationId; после построения и мутаций запускаются проверки IR. Потеря или конфликт scope/location — диагностируемый compiler invariant failure. Если добавятся оптимизации, их debug-preservation контракт проверяется отдельно.

## 6. Пути, файлы и единицы компиляции

Один `.luch`-модуль соответствует SourceFile; debug compile unit следует существующей единице LLVM module/codegen. Пути не сокращаются до basename. `DIFile` и compilation directory формируют воспроизводимый логический путь относительно корня исходников; абсолютный путь машины можно remap существующим prefix-map механизмом.

Проверяются несколько модулей, одинаковые basename в разных каталогах, пробелы/Unicode в пути и перенос дерева. Поиск перенесённых исходников документируется через `directory`/`set substitute-path`; исходник пользователя не заменяется именем сгенерированного `.ll` или `.s`. Хеш содержимого исходников сохраняется в build manifest; если GDB читает изменённый файл, tooling предупреждает о несовпадении до утверждения результата. См. [GDB Source Path](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Source-Path.html).

## 7. Профили сборки и артефакты

Проектируемый CLI: `--debug-info=none|line|full`; в отсутствии существующего алиаса `-g` означает `full`. Это предложение интерфейса будущего compiler, а не уже работающая команда. Метаданные и оптимизация независимы. Воспроизводимый debug codegen — O0, без inlining/tail-call elimination и иных frontend/backend passes, нарушающих поддерживаемые шаги. `line` и `full` используют одинаковые правила debug codegen; переключение metadata level не меняет семантику.

| Значение | Данные |
|---|---|
| none | Нет требования source debugging; сохраняется прежний release/codegen контракт |
| line | Файлы, строки, функции и необходимый обычный unwind; P0 |
| full | Всё line плюс поддержанные scalar types, scopes, параметры и переменные; P1 |

Для начального профиля выбрать DWARF 4, как в проверочном проектном runtime, и подтвердить совместимость на реальных инструментах G0. DWARF 5 допускается отдельным проверенным изменением матрицы. Режим line не приравнивается механически к LLVM LineTablesOnly: emitter должен сохранить достаточно описаний функций для P0. Настройка выбирается проверкой итогового ELF, а не названием enum API.

LineTablesOnly может обеспечивать строки и function/file/line stack traces без variable DIE; отсутствие DISubprogram DIE само по себе не проваливает P0 при корректных symbols/CFI и прохождении динамических проверок. В измеренном Clang22 порядок `-gdwarf-4` и `-gline-tables-only` менял фактический уровень emission. Выбранная интеграция обязана проверять effective mode; это наблюдение не является универсальным рецептом флагов. [Досье LLVM](../research/gdb-integration/01-source-and-llvm.md).

Для каждой сборки сохраняются `program.elf`, `program.bin`, linker map и `build-manifest.json` в каталоге её profile/target. Manifest включает schema version, source hashes, compiler revision, command argv, tool versions, debug/codegen modes, DWARF version, target/ABI, linker-script hash, ELF/BIN hashes и адреса загружаемых диапазонов. Использовать существующий build report, если он есть.

Оба файла происходят из одной линковки. Сырой BIN содержит образ загрузки; ELF остаётся на хосте с symbols/DWARF. Нельзя поместить DWARF в BIN добавлением загружаемой секции или затереть исходный ELF командой objcopy без output path. Секции `.debug_*`/host unwind не должны увеличивать загружаемые сегменты или нарушать размер cLab image. `--gc-sections` и custom linker scripts проверяются на final ELF, stripping в debug profile запрещён. Основание: [llvm-objcopy](https://llvm.org/docs/CommandGuide/llvm-objcopy.html).

**Конфликт источника:** формулировка проектных требований о DWARF внутри бинарных файлов уточняется в этой проектируемой интеграции как ELF с DWARF и парный raw BIN. Нормативный `docs/requirements.md` в другой ветке остаётся неизменным; перед реализацией владельцу требований нужно принять это толкование.

## 8. LLVM metadata, типы и видимость

Emitter формирует `DICompileUnit`, `DIFile`, `DISubprogram` и связь с LLVM Function, `DILocation`, lexical scopes; в full — `DIBasicType`, `DISubroutineType`, `DILocalVariable`, global-variable expressions и records. Module flags для версии DWARF/debug info соответствуют выбранной сборке LLVM. Metadata финализируется и проверяется штатным verifier; invalid debug info не игнорируется как warning успешной сборки.

Использовать один поддержанный формат variable records в LLVM module, предпочтительно debug records; не смешивать их с legacy llvm.dbg.* intrinsics. Точный сериализованный синтаксис и API фиксируются по версии G0. Это применимо и к текстовому IR emitter. Основание: [LLVM Source Level Debugging](https://llvm.org/docs/SourceLevelDebugging.html).

P1 mapping:

| Тип/объект «луча» | Обязательное отображение |
|---|---|
| i8/i16/i32 | signed base type, 8/16/32 бит, корректное расширение и значения границ |
| u8/u16/u32 | unsigned base type той же ширины |
| bool | boolean encoding, 8-битное размещение в памяти по языку; возможное SSA i1 не превращает объект в 1-битный |
| параметр | Исходное имя, аргументный номер, scalar type, function scope, локальная копия значения |
| let | Уникальный DeclarationId, исходное имя, точка декларации, область доступности и location |
| static | Имя и linkage, тип, исходный файл, адрес через реальный символ/relocation |

В O0 рекомендуется стабильный stack slot для параметров/let, если текущий codegen ещё не обеспечивает корректное отслеживание SSA values. Stack slot не делает переменную volatile и не вводит новые наблюдаемые обращения языка. `#dbg_declare` описывает адрес, value records — значение; это различие проверяется. После RA locations отражают фактический PC, включая переход параметра из регистра в стек. Кэшировать номер аппаратного регистра во frontend запрещено.

Повторный let в одном блоке создаёт отдельную declaration identity и область доступности согласно семантической модели языка. Снимок языка не решает однозначно, какое x видно внутри `let x: i32 = x + 1;`: до реализации этого случая G0 фиксирует утверждённое правило и semantic test. Debug emitter не выбирает binding самостоятельно. Базовые shadowing fixtures используют независимые константные initializer. Для scope encoding допускаются проверенные lexical ranges/start-scope mechanisms и синтетические вложенные lexical scopes, если они отражают семантику. Одна переменная с изменённым типом вместо двух деклараций недопустима. Вложенное shadowing восстанавливает внешнее имя после блока. `for`-init не виден после цикла.

До инициализации или вне scope значение не показывается как достоверное. На executable checkpoints O0 поддержанные живые скаляры должны читаться; `optimized out` там считается дефектом, а не допустимым результатом. На промежуточных инструкциях prologue недоступность возможна и описывается фактическими ranges.

Исходное имя и linkage name хранятся раздельно. Переиспользуется существующий mangling; при его отсутствии G0 определяет стабильную взаимно однозначную таблицу module/name → symbol без коллизий. Для однозначных имён `print x` и breakpoint по function symbol работают; для конфликтующих модульных имён документируется проверенная форма поиска, без ожидания нового demangler.

Проверяются и допустимые имена «луча», являющиеся keywords выбранного expression parser GDB, например `auto`/`long` у C-профиля. Для них необходима реально проверенная quoting/qualified symbol/API форма доступа; нельзя обещать любой исходный identifier в неэкранированном `print`. Невозможность прочитать обязательную P1 переменную не маскируется сменой имени теста. [Досье scopes и language compatibility](../research/gdb-integration/02-variables-and-scopes.md).

**Языковой профиль GDB:** начальный кандидат — явно ограниченный C-совместимый scalar debug profile с DW_LANG_C99 после проверки layout/ABI P1. Он не объявляет весь «луч» языком C и не обещает его `as`, `@builtins`, saturating operators или enum/str expressions. Не назначать произвольный собственный DW_LANG. Перед принятием проверить простые имена и scope в принятом GDB; minimal может быть диагностическим fallback, но потеря P1 не выдаётся за успех. Основание: [GDB unsupported languages](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Unsupported-Languages.html).

Fixture фиксирует фактический working language после выбора frame (`show language`) и принятую manual/auto policy: DW_LANG или расширение файла сами по себе не доказывают, какой expression parser использован. [Manual selection](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Manually.html), [automatic selection](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Automatically.html).

## 9. Unwind и шаги

Line tables недостаточно для `bt`, `next` и `finish`. Используются механизмы LLVM ARM backend с CFI, соответствующей фактическим SP/LR/callee-saved registers и прологам/эпилогам. Для этого Arm-профиля требуется host `.debug_frame`: это нормативная обязанность [AADWARF32 2025Q4, issue 2026-01-23](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/aadwarf32/aadwarf32.rst), а не только предпочтение проекта. Любое исключение требует отдельного обоснования применимого ABI и пересмотра этого контракта. Наличие `uwtable`, frame pointer или `.ARM.exidx` не заменяет `.debug_frame` и динамические проверки. [Досье ARM/ELF](../research/gdb-integration/03-arm-unwind-and-artifacts.md).

Не включать ARM EHABI runtime с неразрешёнными `__aeabi_unwind_*` только ради host debugging. Существующие unwind sections рантайма сохраняются. При необходимости debug frame pointer включается согласованно с ABI, но не подменяет проверку caller locals и нескольких return paths. Используется штатный backend, без ручной привязки CFI к придуманным стековым смещениям. См. [LLVM uwtable](https://llvm.org/docs/LangRef.html#function-attributes).

Проверки: leaf и non-leaf, цепочка main→worker→increment, несколько возвратов, прямая и взаимная рекурсия (разрешены языком), выбор caller frame с чтением скаляров. `finish` действительно выполняет callee до возврата; GDB `return` не используется. Подсветка statement обозначает следующую исполняемую инструкцию; assertions различают состояние до и после присваивания.

## 10. Запуск и подключение

### 10.1 Общие требования host tools

Пути исполняемых файлов и аргументы передаются как argv, без сборки shell-команды из пользовательских строк. Отдельные параметры: executable ELF, manifest, profile, server endpoint, probe/target config, launch либо attach, timeouts. На входе проверяются ELF, target, manifest и пригодность symbols/source data. Подключение к недоступному server завершается диагностикой по deadline, а не бесконечным ожиданием.

Tools запускают только необходимые процессы; их stdout/stderr постоянно вычитываются. При завершении или timeout останавливаются только созданные ими GDB/server/QEMU, чужой OpenOCD не убивается. Порты по умолчанию локальные; конфликт сообщает занятый endpoint. Startup настройки GDB задаются явным script; автоматическое исполнение непроверенных project/source scripts не требуется. Конфигурация probe/transport выбирается по реальной плате; нельзя брать F103/stm32f1x из общего примера для F407.

### 10.2 Flash launch на физическом STM32

После проверки probe config запустить OpenOCD с F407-compatible target. GDB читает `program.elf` как symbols, соединяется с server, останавливает/reset target по проверенной board sequence, выполняет `load`, проверяет неизменяемые диапазоны образа и останавливается на исполняемом checkpoint из manifest. Reset после load допустим только если проверенный flash/startup профиль это предусматривает. CPU начинает работу через корректный startup, без подмены main ручной записью PC.

В verification учитывать Thumb addresses и memory map. Не записывать файлы clab/qemu по flash addresses. Аппаратные breakpoint ограничены; получать фактический лимит сервера, последовательно удалять лишние точки и оставлять ресурс для next/finish. Ошибка вставки точки — отдельная диагностика, не повод молча продолжить. Основание: [OpenOCD GDB](https://openocd.org/doc-release/html/GDB-and-OpenOCD.html).

### 10.3 Attach

Attach загружает symbols на хосте и подключается к существующей firmware; автоматические load, flash erase, reset и изменение PC запрещены. Halt policy задаётся явно; attach может останавливать CPU и не обещает незаметности для времени/периферии. Проверяются также OpenOCD connect hooks, способные вызвать reset или другие действия. Основание: [OpenOCD target events](https://openocd.org/doc/html/CPU-Configuration.html).

Хеш ELF подтверждает хостовый файл, но не образ в устройстве. Если возможно, неизменяемые executable/readonly ranges сравниваются с выбранным ELF до установки программных точек. Отчёт хранит непустые диапазоны address/length, sections, LMA/VMA, halted state и метод `crc32|byte-readback|unknown`. `compare-sections -r` может использовать remote qCRC32 и в исследованном GDB source сравнивает LMA; совпадение CRC не является побайтовым чтением или криптографической аттестацией. При VMA≠LMA отдельно проверяется исполняемая копия. Строгий D17 требует подтверждённого byte-readback нужных диапазонов с явной политикой debugger/server caches, trusted readonly memory и breakpoint shadowing; одна команда такого подтверждения не даёт. CRC-only результат фиксируется как ограниченная проверка, без строгого PASS. Основание: [qCRC protocol](https://sourceware.org/gdb/current/onlinedocs/gdb.html/General-Query-Packets.html), [исследованный GDB source](https://gnu.googlesource.com/binutils-gdb/+/d01e823438c7dc264d6885fbbfeace4d8955dcb7/gdb/remote.c).

Mutable `.data` после выполнения не сравнивается с initializer как доказательство mismatch. Если чтение или его полнота не подтверждены, manifest происхождения фиксируется со статусом `firmware identity unverified`; строгий D17 не получает PASS. Несовпадение — запрет считать source debugging достоверным, с явным выходом из процедуры проверки, а не автоматическое перепрограммирование.

### 10.4 RAM/QEMU/cLab

Для RAM нет универсального reset после load. G0 фиксирует начальные SP/PC/VTOR и маршрут startup из реального загрузочного контракта. При портировании экспериментального runtime target addresses берутся из linker script/ELF: clab vector base 0x2000D000, qemu RAM base 0x20000000 в исследованной версии; адреса не используются для любого образа без проверки.

Generic loader, установивший PC, ещё не воспроизводит Cortex-M reset: отдельно проверяются MSP, Thumb state и VTOR/startup. Для F407 дополнительно фиксируются BOOT/MEMRMP и alias начальных vector fetches: [RM0090 Rev17, §2.4 pp69–70; §9.2.1 pp289–290, хеш прочитанного PDF](../research/notes/hpr-gap-runtime-01.md). Профиль документирует, какие значения устанавливает загрузчик и что делает сам startup. Подмена всего маршрута прямым вызовом main не допускается. [Сопоставление reset/loader](../research/gdb-integration/04-launch-attach-and-targets.md).

QEMU использует netduinoplus2 и gdbstub, с профильным образом. Сначала минимальным smoke test проверить остановленный запуск и старт от reset; `-S` допустим по QEMU, но в проектном эксперименте был описан проблемный порядок continue. Это открытый воспроизводимый вопрос: тест должен проверить wait/MI async handling, не объявлять `-S` глобально неработающим. Схема двойной загрузки BIN из старого probe — возможная основа, а не контракт всякого QEMU launch. См. [QEMU GDB](https://www.qemu.org/docs/master/system/gdb.html), [STM32 models](https://www.qemu.org/docs/master/system/arm/stm32.html).

cLab подтверждён как загрузка BIN и чтение trace после штатного завершения; GDB endpoint не подтверждён. Интерактивная остановка и вечный park не применяются как критерий успешного cLab-сеанса: по локальному контракту нужны checksum и сигнал завершения/reset. cLab integration проверяется отдельным обычным прогоном. QEMU не подтверждает RCC/DWT timing, GPIO, watchdog, реальный probe или лимиты аппаратных точек STM32.

Наблюдение старого probe о нулевых clock registers не означает полного отсутствия RCC во всех версиях QEMU: документация master описывает частичную поддержку reset/enable. Возможности выбранной версии проверяются отдельно; general QEMU -S остаётся поддержанным механизмом до воспроизведения конкретного сбоя runner.

## 11. Состояние GDB и диагностика

Начальная реализация — CLI/scripts или существующий GDB Python runner, если Python поддерживается принятой сборкой GDB. Полноценный MI/DAP adapter ради интеграционного теста не создаётся. Если MI уже используется, он обязан:

- Коррелировать результаты с command tokens, разбирать tuples/lists/escaping; сообщения stderr не трактуются как MI data.
- Async records обычно не имеют command token. Ожидаемая остановка связывается с текущими session/inferior/thread и execution generation, stop reason, breakpoint ID и PC; нельзя требовать token у каждого `*stopped`. Generation не извлекается из stop и сама не доказывает его свежесть: требуются привязка к экземпляру сеанса, упорядоченный обработчик records и завершение предыдущего action перед следующим. Неоднозначная корреляция не принимается как успех и проверяется D19 transcript cases. Pending action и ожидание регистрируются до отправки execution command, чтобы не потерять быструю остановку.
- Для зависимых команд дождаться ответа и необходимого состояния; после исполнения дождаться соответствующего `*stopped`, а не только `^running`/`^done`.
- Различать breakpoint, step completion, interrupt, signal/fault, disconnect; SIGTRAP без контекста не доказывает нужный breakpoint. Проверять bp identifier, PC, function и source location.
- Читать переменные только в выбранном остановленном frame; инвалидировать старые handles/values после continue/смены кадра.
- Сохранять полные логи и exit codes при ошибке; обеспечить отдельные deadline для server startup, connect, stop/step и shutdown.

См. [MI input](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Input-Syntax.html), [MI result records](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Result-Records.html).

| Код tooling (предлагаемый) | Сообщение и данные |
|---|---|
| DEBUG_ELF_INVALID | Путь, ELF header/target mismatch или parse error |
| DEBUG_INFO_MISSING | Запрошенный mode и отсутствующая подтверждённая capability |
| DEBUG_SOURCE_MISSING | Логический путь, проверенные search roots, способ remap |
| DEBUG_LOCATION_UNAVAILABLE | Имя, frame/PC, scope и причина отсутствия значения |
| DEBUG_TOOL_UNAVAILABLE | Tool path, версия/ожидаемая возможность, ошибка запуска |
| DEBUG_CONNECTION_FAILED | Endpoint, стадия, deadline или фактическая ошибка |
| DEBUG_BREAKPOINT_RESOURCE | Запрошенная точка, hardware limit и ошибка server |
| DEBUG_UNEXPECTED_STOP | Stop reason, PC, frame; raw log, без выдуманной причины fault |
| DEBUG_IMAGE_MISMATCH | Сравнённый диапазон/хеш и expected/actual build identity |

Коды выше относятся к host tooling, не к кодам runtime ошибок языка. Нельзя выводить причину HardFault только по HFSR.FORCED; диагностика исключений требует полного контекста и вынесена за P0/P1. Не считать отказ подключения дефектом DWARF и отсутствие source symbols неисправностью probe.

## 12. Fixtures и проверяемые ожидания

Предлагаемый минимальный fixture `examples/debug/main.luch`:

```luch
import math;

static RESULT: i32 = 0;

fn main() -> void {
  let input: i32 = 10; // DBG:main.input
  let output: i32 = math.worker(input); // DBG:main.call
  RESULT = output; // DBG:main.store
  while (true) { // DBG:main.park
  }
}
```

`examples/debug/math.luch`:

```luch
fn increment(x: i32) -> i32 {
  let bumped: i32 = x + 1; // DBG:increment.add
  return bumped; // DBG:increment.return
}

pub fn worker(x: i32) -> i32 {
  let bumped: i32 = increment(x); // DBG:worker.call
  let total: i32 = bumped + 5; // DBG:worker.add
  return total; // DBG:worker.return
}
```

Это fixture для локального/физического отладочного запуска, не завершающаяся cLab-программа. Синтаксис основан на snapshot языка и проверяется реальным compiler после G0. На `increment.return`: x=10, bumped=11, стек increment→worker→main. На `worker.return`: bumped=11,total=16. На `main.store` до исполнения RESULT=0,output=16; на `main.park` после store RESULT=16.

Manifest expectations хранит source file, уникальный `DBG:` marker, ожидаемые function/scope и значения до/после; line разрешается из фактического fixture. Дубликат/отсутствие marker — ошибка подготовки теста. Он хранится отдельно от build-manifest, чтобы сборка и oracle не подменяли друг друга. Номер строки не фиксируется вручную как вечная константа.

Дополнительные fixtures: обе ветви if и цикл с известными итерациями; границы всех шести integer types и bool; параметры с последующим изменением локальной копии; caller locals; nested и same-block shadowing с другим типом и независимыми initializer; отдельный initializer-binding тест после утверждения семантики; C-keyword identifiers выбранного compatibility profile; for-init; прямая/взаимная рекурсия с ограниченным входом; leaf/non-leaf и несколько return paths; Unicode/CRLF/path remap; отсутствующая/неисполняемая строка; mismatch ELF; отсутствие symbols; fault вместо ожидаемой остановки.

## 13. Проверка и критерии приёмки

Доказательство имеет четыре независимые стадии: статическая проверка final ELF, разрешение GDB без target, выполнение в QEMU, выполнение на F407/OpenOCD. Успех предыдущей стадии не присваивает PASS следующей. Во всех отчётах записываются команды argv, версии, manifest/hashes, logs, expected/actual и ограничения.

Применить реальные эквиваленты `llvm-dwarfdump --verify`, dumps line/info/frame, ELF header/sections/program headers, symbol table и disassembly с исходными позициями. Для проверки диапазонов допустим readelf/objdump/nm из имеющегося ARM toolchain; дополнительная зависимость не обязательна. Проверять содержимое и адреса, не только наличие `.debug_line` или exit code tools. Не требовать .debug_loclists у DWARF4 или постоянного location.

| ID | Уровень | Условие PASS |
|---|---|---|
| D01 | P0 | Address и symbol breakpoint реально останавливают target на адресе нужной функции |
| D02 | P0 | Source breakpoint разрешён и достигнут в ожидаемом `.luch`, marker/строке и function |
| D03 | P0 | Continue достигает следующей контрольной точки без ручной перестановки PC |
| D04 | P0 | Step переходит main→worker между файлами и worker→increment с правильными call site/callee |
| D05 | P0 | Next исполняет вызов и останавливается у следующего statement caller |
| D06 | P0 | Finish выполняет возврат и останавливается в настоящем caller |
| D07 | P0 | Backtrace increment→worker→main; отдельно recursion и return-path fixtures |
| D08 | P0 | Обе ветви и цикл дают ожидаемые повторяемые source stops |
| D09 | P0 | Stepi/nexti работают на поддержанном target без source metadata; это не PASS source debugging |
| D10 | P0 | Multiple files/basename, remap, spaces, Unicode/non-BMP и CRLF сохраняют правильные source locations |
| D11 | P1 | Все scalar types/params/let имеют ожидаемые значения до и после изменений в живом scope |
| D12 | P1 | Выбор caller восстанавливает его поддержанные параметры и local values |
| D13 | P1 | RESULT=16 на main.park, не только в disassembly/константном ожидании |
| D14 | P1 | Nested и same-block shadowing показывают правильную declaration; initializer case проверяется по утверждённой семантике, а C-keyword names — через проверенную форму доступа |
| D15 | P1 | Locations корректны для PC диапазонов; параметр при переходе register→stack не показывает stale value |
| D16 | Оба | Attach log и server events не содержат download/erase/reset/PC rewrite, halt policy подтверждена |
| D17 | Оба | Target readonly executable ranges соответствуют выбранному ELF; flash/qemu/clab artifacts не перепутаны |
| D18 | Оба | Debug metadata не добавляет загружаемый DWARF/новые runtime deps; BIN сохраняет профильный контракт |
| D19 | Оба | Negative cases отличают missing info, mismatch, timeout, resource exhaustion и unexpected fault |
| D20 | Оба | Timeout/disconnect завершает принадлежащие runner процессы, сохраняет logs и не трогает внешний server |

Для D19 включить transcript cases с tokened result и tokenless stop, stop до обработки command result, повторными running notifications, stale stop предыдущей generation, signal вместо breakpoint и disconnect. Для D20 проверить bounded cleanup своих дочерних процессов, deadlock при заполнении output pipe и сохранение внешнего server. Это тестовый план; прототипы transcripts не выдают за реальную GDB/STM32-сессию. [Досье runner](../research/gdb-integration/05-gdb-state-and-runner.md).

Для теста перехода register→stack использовать поддержанный codegen/prologue checkpoint; если стабильные slots скрывают переход на пользовательской строке, тест исследует соответствующий instruction PC. Нельзя заявить общую register-location поддержку, проверив только один стековый адрес.

Отчёт `research/reports/gdb-acceptance.md`: по каждой среде и D-ID `PASS|FAIL|NOT TESTED`, команда, expected/actual, artifact identity и причина. P0/P1 считаются принятыми на STM32 только после соответствующих аппаратных тестов. Если доступен только QEMU, статус — проверено в QEMU, hardware acceptance pending. Пока отсутствует compiler, текущий статус реализации — NOT IMPLEMENTED, а не PASS за наличие этой спецификации.

## 14. Варианты и выбор

| Вариант | Механизм/место | Сильная сторона | Главный риск | Стоимость, обратимость и проверка |
|---|---|---|---|---|
| A: Только P0 metadata | Минимальные изменения LLVM emitter | Быстро проверяет source mapping | Не выполняет P1 | Низкая; обратим флагом; D01–D10; используется как первый этап |
| B: LLVM metadata + O0 slots | DebugInfoEmitter существующего frontend, штатный backend | Понятные variable locations, соответствует выбранному LLVM | Scope/ABI и unwind требуют проверки | Средняя; отдельный профиль; вся P0/P1 матрица; **выбран** |
| C: Оптимизированный SSA debug сразу | Value/assignment tracking во всех passes | Высокая близость release и debug | Недостоверные values после transform/RA | Высокая; трудно сузить регрессии; отдельные optimized fixtures; отложен |
| D: Инструментировать строки/runtime protocol | Генерация callbacks/trace + свой adapter | Контроль событий без полной DWARF поддержки | Меняет timing/образ, подменяет GDB интеграцию | Высокая; затрагивает firmware; потребовал бы иной контракт; отклонён |

Для B проверка худшего случая — значение в caller после перезаписи регистров и повторный let того же имени. Для A риск ложного успеха закрывается запретом на full при наличии только строк. Условие пересмотра B: фактический compiler не использует LLVM либо ABI не позволяет выбранный scalar debug profile; вернуться к G0 и пересмотреть документ, не внедрять параллельный backend автоматически.

## 15. Порядок реализации, риски и откат

1. G0: карта реальных файлов, рабочий ELF, toolchain/probe и профили. До этого compiler-интеграция остаётся зависимой задачей.
2. SourceManager, ANTLR conversion, AST/IR origin и verifier с Unicode/CRLF tests.
3. P0 metadata и backend unwind; final ELF/offline GDB; затем QEMU и F407 checkpoints.
4. P1 scalar types, slots/records и scopes; все D11–D15 на O0.
5. Launch/attach, manifest identity и negative cases; отчёт по каждой среде, профильная инструкция.
6. Regression обычной сборки/release и отдельный cLab completion/trace smoke, если этот runtime уже интегрирован.

Основные риски: неверная система индексов (SourceManager tests), stale variable location (PC-based tests), потеря scopes после lowering (DeclarationId/verifier), непроверенная ARM unwind (D07/D12), reset RAM не в тот entry (профильный smoke), несовпадающий ELF (D17), остановка времени/периферии (документировать влияние halt). Остановка CPU не гарантирует остановку внешнего оборудования, DMA или watchdog; debugger не используется для доказательства real-time timing.

Реализация изолируется debug profile и host tools; при регрессии запуск debug tools отключается, используется прежний `none`/release путь и сохранённые известные артефакты. Attach-ошибка не запускает автоматический recovery flash/reset. Новые runtime dependencies и изменения ABI не являются допустимым скрытым побочным результатом интеграции.

Выходные материалы реализации: compiler/build diff, реальные `.luch` fixtures и expectations, ELF/DWARF tests, GDB assertions, launch/attach configs, toolchain report, инструкция и честный отчёт P0/P1. Спецификация и её индекс обновляются при изменении этих контрактов.
