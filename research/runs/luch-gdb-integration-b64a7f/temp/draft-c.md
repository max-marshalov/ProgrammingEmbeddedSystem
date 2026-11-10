# Как довести интеграцию GDB до проверяемого результата

Для «луча» нужен последовательный ввод: сначала подтвердить compiler/toolchain и формат артефакта, затем source stepping обычных функций, после этого — живые скалярные значения. Центральное правило приёмки: значение считается достоверным только для проверенного образа, допустимого состояния запуска и текущего остановленного кадра. LLVM предоставляет представление исходных объектов, а GDB — чтение значений в контексте кадра; связывание этих механизмов остаётся обязанностью системы. [33](https://llvm.org/docs/LangRef.html) [70](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Frames-In-Python.html)

Исследование начато 2026-10-29 и продолжено 2026-11-10. Сохранённые [контрольные результаты](../../../experiments/gdb/README.md) относятся к первой дате. Компилятор «луча» на исследованной ветке main не найден; final firmware ELF, ARM-GDB/QEMU/STM32-сессии не выполнялись. Все D01–D20 остаются NOT TESTED для реальной интеграции. Документ ниже определяет решения и способ их доказать, а не объявляет готовый debugger.

## 1. Готовность проекта и совместимость инструментов

Первая поставка должна начинаться с G0 — таблицы реальных возможностей. Для LLVM фиксируются путь, версия, target и принятие минимального IR с выбранными debug records. Для GDB — поддержка ARM, DWARF, выбранного интерфейса автоматизации и чтения final ELF. OpenOCD отдельно проверяется на конкретном адаптере и target: его руководство требует GDB со знанием целевого CPU. Наличие executable с подходящим именем таким доказательством не является. [75](https://openocd.org/doc/html/GDB-and-OpenOCD.html)

Состояния `published`, `installed`, `compatible` следует хранить раздельно. В историческом PATH-аудите Clang22.1.7 действительно создавал ARM objects, хотя его host target был x86_64. Найденный GDB17.2 имел Python, но отказал в `set architecture arm`; последующая успешная команда оставила общий exit code0. Поэтому G0 проверяет итоговую architecture и отдельную ошибку, а не только код завершения процесса. [Полный журнал capability audit](../../../experiments/gdb/tool-capabilities-result.json).

На текущем этапе полезен минимальный offline smoke: разобрать debug IR принятой версией, создать ARM object, выполнить финальную линковку реальным linker script, прочитать symbols/lines/frames и открыть ELF в ARM-GDB без подключения. Каждая стадия даёт собственный результат. Структурный DWARF verifier проверяет связи и диапазоны, но не способен установить ожидаемое пользовательское значение на конкретной строке. [38](https://llvm.org/docs/CommandGuide/llvm-dwarfdump.html)

Автоматизация должна следовать существующей архитектуре compiler. Точный LLVM23.1 C header содержит функции создания auto/parameter descriptors и вставки declare/value records с предусловием нового debug format. Это основание проверить возможности текущего binding, а не автоматически добавлять JNI или менять весь emitter. Если compiler уже пишет текстовый IR, достаточно доказать принятие его minimal case выбранным LLVM. [27](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/include/llvm-c/DebugInfo.h)

Документация current/master и выполненный тест конкретного binary отвечают на разные вопросы. Для исходной грамматики records опорой служит прочитанный тег llvmorg-23.1.0; дальнейшее принятие parser/verifier всё ещё необходимо. Релизный номер в manifest не заменяет такой тест, особенно если binding собран против другой версии native library. [28](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/docs/SourceLevelDebugging.md)

## 2. Координаты, пути и происхождение кода

Практическая точка входа — один SourceManager, сохраняющий оригинальные UTF-8 bytes. ANTLR CodePointCharStream считает Unicode code points; Kotlin Char представляет UTF-16 unit. Поэтому прямое присваивание token index байтовому offset ломается на non-BMP символах, даже когда обычные ASCII fixtures выглядят правильно. Перевод должен явно знать единицы измерения входа и выхода. [53](https://www.antlr.org/api/Java/org/antlr/v4/runtime/CodePointCharStream.html) [56](https://kotlinlang.org/docs/characters.html)

Token API использует включительный stop index и допускает отсутствующие optional indices. Для собственного полуоткрытого SourceSpan нужно отдельно обработать конец token, EOF и synthetic nodes. Длина UTF-8 кодирования очередного code point важна при вычислении end offset; прибавление единицы к UTF-16 index не является универсальным переводом. [54](https://www.antlr.org/api/Java/org/antlr/v4/runtime/Token.html)

Reference model уже показал конкретное расхождение: после кириллицы и emoji при CRLF token `let` начинается на code-point18, UTF-16index19 и byte31. Это [контроль арифметики](../../../experiments/gdb/source-coordinates-result.json), а не запуск ANTLR/Kotlin. Настоящий D10 должен извлечь spans из actual frontend и сопоставить их с независимыми ожидаемыми raw-byte ranges, включая отсутствие последнего newline.

Source identity включает логический путь и содержимое. GDB умеет искать исходники и заменять префикс записанного каталога через source-path substitution, но найденный файл сам по себе не доказывает совпадение с компиляцией. Поэтому manifest хранит source hashes, а remap тестируется на перемещённом дереве, одинаковых basename, пробелах и Unicode в пути. [58](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Source-Path.html)

Lowering должен переносить происхождение через AST/IR как часть данных: исходная операция, локация и семантический scope. DILocation требует scope, поэтому location без связи с исходной функцией нельзя считать достаточной. Для служебной инструкции без достоверного пользовательского origin лучше явно оставить отсутствие позиции, чем назначить случайную строку ради красивого stepping. Предложенный контракт проверяется до появления target. [33](https://llvm.org/docs/LangRef.html)

Путь не следует собирать shell-конкатенацией. MI имеет собственные правила параметров, C-string escaping и отделения options от аргументов. Нужны отдельные argv и MI encoders с fixtures для кавычек, обратных слешей, ведущего дефиса и пробелов. Иначе корректный DWARF будет сопровождаться неверной командой breakpoint или загрузкой другого файла. [68](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Input-Syntax.html)

## 3. LLVM, DWARF и значения переменных

Первая реализация описывает ограниченный scalar P1: i8/i16/i32, u8/u16/u32 и bool, параметры, let/static и подтверждённые scopes. Metadata хранит размер и encoding исходного типа, а не произвольного SSA контейнера. `DIBasicType`, `DILocalVariable`, `DISubprogram` и lexical blocks составляют обычную модель LLVM; итоговые physical locations определяет backend. [33](https://llvm.org/docs/LangRef.html)

Рекомендую начать со стабильных O0 stack slots, если существующий codegen ещё не отслеживает изменения SSA values. Declare record получает адрес объекта, value record — значение; эти контракты нельзя менять местами. Точная документация LLVM23.1 подтверждает минимальный declare/value путь и запрещает смешивать новый формат с legacy intrinsics в одном module. Assignment tracking нужен только при отдельной подтверждённой необходимости. [28](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/docs/SourceLevelDebugging.md)

Slot упрощает адресацию, но не устанавливает видимость и инициализацию. Нужна отдельная идентичность декларации: два let с именем x остаются разными исходными объектами, даже если backend повторно использует память. DWARF location lists описывают меняющееся хранение, а `DW_AT_start_scope` позволяет сузить область объекта внутри блока. Реальная поддержка выбранного encoding проверяется на GDB. [42](https://dwarfstd.org/doc/DWARF4.pdf)

Семантика повторного initializer остаётся открытой: снимок языка не выбирает однозначно объект x в `let x: i32 = x + 1;`. Debug emitter не должен решать этот вопрос. Для baseline shadowing используются независимые константные initializer; различающий тест добавляется после утверждения semantic contract. Возможности DWARF задают способ описания принятой семантики, но не принимают языковое решение. [42](https://dwarfstd.org/doc/DWARF4.pdf)

C-совместимый scalar debug profile допустим как кандидат, а не как заявление о полном языке C. GDB предлагает minimal для неподдержанных языков; смена DW_LANG не создаёт parser «луча». Отдельно проверяются допустимые исходные имена `auto`/`long`, которые конфликтуют с C keywords: требуются реально работающая форма доступа и честная диагностика, а не переименование fixture ради PASS. [59](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Unsupported-Languages.html)

Каждое P1 assertion должно связывать marker, фазу исполнения, declaration, тип, frame и значение. Перед присваиванием проверяется старое состояние, после соответствующего шага — новое. Чтение caller locals заново выбирает caller frame; старый frame handle нельзя переносить через continue/finish. GDB Frame API прямо связывает пригодность объекта с существованием соответствующего кадра. [70](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Frames-In-Python.html)

Это также определяет границу `optimized out`: на обязательном O0 checkpoint поддержанная живая переменная должна читаться, иначе P1 не принят. На промежуточном prologue PC значение может быть недоступно, если диапазон ещё не начался. Нельзя показывать stale register вместо честной недоступности; диапазоны location и source scope проверяются раздельно. [42](https://dwarfstd.org/doc/DWARF4.pdf)

## 4. Стек ARM и границы поддержки

Backtrace требует правил восстановления caller, а не только строк исходника. Для выбранного Arm32 профиля AADWARF32 редакции2025Q4, issue2026-01-23 требует `.debug_frame` от producers relocatable files и определяет CFA через call-site SP предыдущего кадра. Значит, проект должен сохранить host CFI до final ELF и проверить её против фактического пролога/эпилога. [23](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/aadwarf32/aadwarf32.rst)

Frame pointer сам по себе не закрывает этот контракт. AAPCS32 определяет alignment и сохранение регистров, оставляя frame-chain policy зависимой от платформы. Поэтому compiler использует штатный backend, а приёмка сопоставляет SP/LR/saved-register rules с disassembly и затем выполняет цепочку вызовов, рекурсию и разные return paths. Ручные frontend offsets здесь будут вторым, ненадёжным описанием machine layout. [24](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/aapcs32/aapcs32.rst)

Существующие EHABI tables не следует автоматически считать заменой debugger CFI. Сохранённый Clang22 control показал `.debug_frame` без новых undefined runtime symbols при отключённых unwind tables; добавление `-funwind-tables` создало зависимость от `__aeabi_unwind_cpp_pr0`. Это наблюдение [C object control](../../../experiments/gdb/clang-arm-result.json), которое не распространяется автоматически на LLVM23 или final firmware.

Инструменты проверки также разделены: readelf имеет отдельные dumps для frames, decoded lines и ARM unwind, а llvm-readobj умеет структурированно показывать ELF/ARM attributes. Наличие трёх FDE полезно, но ещё не доказывает восстановление caller value в конкретном PC. Статический отчёт должен сохранять диапазоны и rules, а динамический — ожидаемые кадры и значения. [8](https://sourceware.org/binutils/docs/binutils/readelf.html) [17](https://llvm.org/docs/CommandGuide/llvm-readobj.html)

Thumb symbol value и адрес инструкции различаются младшим битом согласно закреплённому AAELF32. Нормализация допустима лишь там, где этого требует представление адреса; нельзя безусловно очищать бит во всех metadata и manifest полях. D01 проверяет фактическую остановку в функции, а не равенство двух текстовых адресов разного назначения. [21](https://github.com/ARM-software/abi-aa/blob/2025Q4/aaelf32/aaelf32.rst)

Первые гарантии ограничиваются ordinary functions. ISR/exception frames, RTOS, FPU-context switching и optimized variables требуют собственных fixtures и явно расширяют поддержку. Успешный стек main→worker→increment не доказывает эти случаи. Даже обычный D12 закрывается только после восстановления поддержанных caller locals, потому что красивых имён в backtrace недостаточно. [23](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/aadwarf32/aadwarf32.rst) [70](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Frames-In-Python.html)

## 5. Артефакты, запуск и подключение

Сначала связываются build manifest, source hashes, ELF, BIN и профиль. Linker различает LMA — где хранится загружаемое содержимое, и VMA — где объект исполняется или используется. Например, startup может копировать initial data из ROM в RAM. Поэтому изменённая `.data` после запуска не обязана совпадать с initializer; проверяемые immutable ranges выбираются по назначению и фазе. [15](https://sourceware.org/binutils/docs/ld/Output-Section-LMA.html)

Финальная линковка должна сохранить host debug sections без превращения их в память устройства. Одного `NOLOAD` недостаточно, поскольку allocation и загрузка не тождественны. D18 проверяет SHF_ALLOC, PT_LOAD, секции и runtime dependencies именно final ELF, а BIN — на соответствие реальному loader contract. Relocatable object control не закрывает эту стадию. [16](https://sourceware.org/binutils/docs/ld/Output-Section-Type.html) [17](https://llvm.org/docs/CommandGuide/llvm-readobj.html)

Для firmware identity нельзя приравнивать `compare-sections` к полному byte-readback. GDB remote protocol допускает `qCRC:addr,length`, возвращающий CRC32 блока. Такой match полезен для поиска несоответствия, но не сохраняет все target bytes и не является криптографической аттестацией. Runner сохраняет метод `crc32|byte-readback|unknown`, диапазоны и факт остановки target. Проектный строгий D17 требует подтверждённого byte-readback; CRC-only остаётся явно сниженным уровнем гарантии без строгого PASS. [30](https://sourceware.org/gdb/current/onlinedocs/gdb.html/General-Query-Packets.html)

Закреплённый upstream `remote.c` сравнивает непустые SEC_LOAD sections, при `-r` дополнительно SEC_READONLY, и использует LMA. Если код копируется для исполнения по VMA, успешное LMA-сравнение не доказывает идентичность исполняемой копии. Для строгого D17 отдельно проверяются нужные VMA ranges, реальный remote-read path и политика caches/trusted-readonly/breakpoint shadows. Снимок implementation не устанавливает поведение неизвестного server. [31](https://gnu.googlesource.com/binutils-gdb/+/d01e823438c7dc264d6885fbbfeace4d8955dcb7/gdb/remote.c)

Первичную проверку выполняют до установки software breakpoints, чтобы не спутать внедрённые инструкции с прошивкой. Отрицательный D17 должен обнаружить контролируемое изменение байта проверяемого диапазона. При невозможности подтверждённого чтения остаётся `firmware identity unverified`; нельзя молча прошить устройство для устранения неизвестности. Это проектная политика уровня доказательства поверх разных механизмов GDB. [30](https://sourceware.org/gdb/current/onlinedocs/gdb.html/General-Query-Packets.html) [31](https://gnu.googlesource.com/binutils-gdb/+/d01e823438c7dc264d6885fbbfeace4d8955dcb7/gdb/remote.c)

Flash launch и RAM launch получают отдельные профили. PM0214 описывает reset MSP и PC через таблицу векторов и VTOR; запись одного PC загрузчиком не создаёт полный reset state. Для F407 RM0090 Rev17, §2.4 pp69–70 и §§9.2/9.2.1 pp289–290 дополнительно задаёт BOOT alias и MEMRMP. Реальная проводка BOOT/reset и текущее состояние стенда ещё не измерены. [22](https://www.st.com/resource/en/programming_manual/pm0214-stm32-cortexm4-mcus-and-mpus-programming-manual-stmicroelectronics.pdf) [29](https://www.st.com/resource/en/reference_manual/dm00031020-stm32f405415-stm32f407417-stm32f427437-and-stm32f429439-advanced-armbased-32bit-mcus-stmicroelectronics.pdf)

Поэтому G0 фиксирует адаптер, transport, reset wiring, адреса и startup route конкретной платы. RAM-профиль подтверждает стек, таблицу векторов, entry и достижение checkpoint через runtime initialization; универсального «reset после каждой загрузки» нет. OpenOCD прямо рассматривает reset как зависимый от системы, а не как переносимый рецепт из чужого примера STM32. [78](https://openocd.org/doc/html/Reset-Configuration.html)

Attach требует аудита server hooks. Отсутствие load/reset/erase в клиенте не запрещает OpenOCD выполнять gdb-attach handlers; default handler включает halt. Профиль определяет допустимую остановку и хранит server config/log, чтобы D16 доказывал отсутствие programming/reset/PC rewrite во всём flow. Если версия поддерживает запрет flash programming, это дополнительная настройка подготовленного attach server, а не молчаливая мутация внешнего сервера. [76](https://openocd.org/doc/html/CPU-Configuration.html) [77](https://openocd.org/doc-release/html/Server-Configuration.html)

QEMU использует собственный проверенный профиль: `-S` документирован как ожидание GDB, а generic loader определяет загрузку и при cpu-num установку PC, не обещая полную Cortex-M инициализацию. Старый сбой continue следует воспроизвести с правильным async ожиданием. Netduinoplus2 моделирует F405 и частичный RCC; это не аппаратная приёмка F407. cLab остаётся отдельным completion/checksum-контрактом из проектных снимков; его GDB endpoint не подтверждён. [79](https://www.qemu.org/docs/master/system/gdb.html) [80](https://www.qemu.org/docs/master/system/generic-loader.html) [81](https://www.qemu.org/docs/master/system/arm/stm32.html)

## 6. Проверка D01–D20 и решения для спецификации

Runner должен разделять результат команды и состояние CPU. MI token коррелирует result record, а async notifications обычно tokenless; повторные `*running` допустимы. Значит, локальная модель содержит session/artifact/inferior/thread/executionGeneration и pendingAction. Generation — поле tooling, не новое обещание протокола. PendingAction регистрируется до отправки execution command, чтобы быстрый stop не потерялся между send и началом ожидания. [64](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Output-Syntax.html) [66](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Async-Records.html)

В первой версии execution actions сериализуются. После resume старые frame/value handles инвалидируются; успешный stop требует ожидаемых reason, breakpoint/location, PC/function/source и текущего контекста. Signal вместо breakpoint, stale stop прошлого запуска и обычное `^done` не завершают тест успешно. MI async mode задаётся до запуска/attach и проверяется по capabilities, поскольку доступность команд во время исполнения зависит от target. [66](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Async-Records.html) [85](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Asynchronous-and-non_002dstop-modes.html)

Если в принятой ARM-GDB доступен Python, events и typed Frame API уменьшают зависимость от human CLI. Подписки явно регистрируются и снимаются; MI fallback разбирает вложенные tuples/lists, escaping и stream records. Выбор интерфейса автоматизации делается после capability probe. Автозагрузка scripts задаётся через конкретные trusted paths, без глобального расширения safe-path. [69](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Events-In-Python.html) [70](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Frames-In-Python.html) [74](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Auto_002dloading-safe-path.html)

Ожидания делятся на server startup, connect, execution stop, shutdown и общий deadline. stdout/stderr постоянно вычитываются: Java Process предупреждает о блокировке ограниченных pipe buffers. Timeout записывает последнюю стадию и события, завершает pending action и запускает ограниченный teardown. Python `Popen` и high-level run имеют разные обязанности cleanup, поэтому один catch Timeout не обеспечивает завершение процессов. [51](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/Process.html) [50](https://docs.python.org/3/library/subprocess.html)

Ownership хранится отдельно для созданных GDB/QEMU/OpenOCD и внешнего server. D20 запрещает kill по имени executable: ProcessHandle указывает на повторное использование PID и асинхронность наблюдений, а descendants — лишь snapshot. Реализация должна учитывать ОС и проверять позднего потомка при teardown; внешний server после сбоя остаётся работающим. Это ещё не выполненный process-tree test. [52](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/ProcessHandle.html)

План проверок связывает каждый результат с уровнем доказательства:

| Критерии | Следующая необходимая проверка | Текущий статус |
|---|---|---|
| D01–D03 | Реальные address/symbol/source breakpoint и continue на выбранной firmware | NOT TESTED |
| D04–D06 | Step/next/finish с правильным callee/caller, без перестановки PC | NOT TESTED |
| D07–D09 | Ordinary stack, recursion/return paths, ветви/циклы и machine stepping | NOT TESTED |
| D10 | Actual frontend spans, multi-file/remap/Unicode/CRLF | NOT TESTED; reference model отдельно PASS |
| D11–D15 | Все scalars, caller locals, RESULT=16, shadowing и register→stack ranges | NOT TESTED; C metadata control отдельно PASS |
| D16–D18 | Attach hooks, доказанный метод identity, final ELF/BIN и отсутствие новых runtime deps | NOT TESTED |
| D19–D20 | Fault/mismatch/resource/timeout, tokenless/stale events и owned cleanup | NOT TESTED |

Эта матрица относится к [D01–D20 спецификации](../../../../specs/2026-10-29-gdb-integration.md), а не к наличию ссылок. Для final ELF используются DWARF verification, readelf/readobj и disassembly; для execution — независимый oracle marker/frame/type/value. Ни одна предыдущая ступень не присваивает PASS следующей. Принимается конкретный проверенный профиль, а unsupported ISR/RTOS/P2 и аппаратная приёмка остаются отдельными обязательствами. [38](https://llvm.org/docs/CommandGuide/llvm-dwarfdump.html) [8](https://sourceware.org/binutils/docs/binutils/readelf.html)

Рекомендую закрепить в R-DEBUG-1 порядок G0→P0→P1 и единый failure bundle: argv, точные версии/пути, artifact/source identity, выбранные диапазоны/метод сравнения, последний result/async record, stop reason/PC/frame, expected/actual, deadline и результаты cleanup. Это делает дефект воспроизводимым: можно различить ошибку compiler, неверную прошивку, startup, CFI и потерянное уведомление, не скрывая их общим «GDB не работает». [64](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Output-Syntax.html) [52](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/ProcessHandle.html)

## Sources

[8] [GNU readelf: frames, decodedline и ARM unwind](https://sourceware.org/binutils/docs/binutils/readelf.html)

[15] [GNU ld: VMA и LMA](https://sourceware.org/binutils/docs/ld/Output-Section-LMA.html)

[16] [GNU ld: NOLOAD не равно non-allocatable](https://sourceware.org/binutils/docs/ld/Output-Section-Type.html)

[17] [llvm-readobj: machine-readable ELF inspection](https://llvm.org/docs/CommandGuide/llvm-readobj.html)

[21] [AAELF32 2025Q4: stable temporal pin](https://github.com/ARM-software/abi-aa/blob/2025Q4/aaelf32/aaelf32.rst)

[22] [ST PM0214: Cortex-M4 reset, MSP, PC и VTOR](https://www.st.com/resource/en/programming_manual/pm0214-stm32-cortexm4-mcus-and-mpus-programming-manual-stmicroelectronics.pdf)

[23] [AADWARF32 2025Q4: датированный контракт debugger CFI](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/aadwarf32/aadwarf32.rst)

[24] [AAPCS32 2025Q4: stack и register preservation](https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/aapcs32/aapcs32.rst)

[27] [LLVM23.1 DebugInfo C API: Declare и DbgValue records](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/include/llvm-c/DebugInfo.h)

[28] [LLVM23.1 SourceLevelDebugging: минимальный textual record contract](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/docs/SourceLevelDebugging.md)

[29] [RM0090 Rev17: F407 boot alias и MEMRMP](https://www.st.com/resource/en/reference_manual/dm00031020-stm32f405415-stm32f407417-stm32f427437-and-stm32f429439-advanced-armbased-32bit-mcus-stmicroelectronics.pdf)

[30] [GDB qCRC: CRC32 заданного диапазона](https://sourceware.org/gdb/current/onlinedocs/gdb.html/General-Query-Packets.html)

[31] [GDB remote.c: compare-sections LMA и CRC fallback](https://gnu.googlesource.com/binutils-gdb/+/d01e823438c7dc264d6885fbbfeace4d8955dcb7/gdb/remote.c)

[33] [LLVM Language Reference — specialized debug metadata](https://llvm.org/docs/LangRef.html)

[38] [llvm-dwarfdump — verify, source and variable coverage options](https://llvm.org/docs/CommandGuide/llvm-dwarfdump.html)

[42] [DWARF Version 4 — object scopes and location lists](https://dwarfstd.org/doc/DWARF4.pdf)

[50] [Python subprocess lifecycle](https://docs.python.org/3/library/subprocess.html)

[51] [Java Process streams and wait](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/Process.html)

[52] [Java ProcessHandle identity and descendants](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/ProcessHandle.html)

[53] [ANTLR CodePointCharStream](https://www.antlr.org/api/Java/org/antlr/v4/runtime/CodePointCharStream.html)

[54] [ANTLR Token API](https://www.antlr.org/api/Java/org/antlr/v4/runtime/Token.html)

[56] [Kotlin characters and Unicode](https://kotlinlang.org/docs/characters.html)

[58] [GDB source search and substitution](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Source-Path.html)

[59] [GDB unsupported languages](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Unsupported-Languages.html)

[64] [GDB/MI Output Syntax](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Output-Syntax.html)

[66] [GDB/MI Async Records](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Async-Records.html)

[68] [GDB/MI Input Syntax](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Input-Syntax.html)

[69] [GDB Events in Python](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Events-In-Python.html)

[70] [GDB Frames in Python](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Frames-In-Python.html)

[74] [GDB Auto-loading Safe Path](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Auto_002dloading-safe-path.html)

[75] [OpenOCD GDB Integration](https://openocd.org/doc/html/GDB-and-OpenOCD.html)

[76] [OpenOCD Target Events](https://openocd.org/doc/html/CPU-Configuration.html)

[77] [OpenOCD Server Configuration](https://openocd.org/doc-release/html/Server-Configuration.html)

[78] [OpenOCD Reset Configuration](https://openocd.org/doc/html/Reset-Configuration.html)

[79] [QEMU GDB Usage](https://www.qemu.org/docs/master/system/gdb.html)

[80] [QEMU Generic Loader](https://www.qemu.org/docs/master/system/generic-loader.html)

[81] [QEMU STM32 Machines](https://www.qemu.org/docs/master/system/arm/stm32.html)

[85] [GDB MI Asynchronous and Non-stop Modes](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Asynchronous-and-non_002dstop-modes.html)
