# Матрица тестов компилятора и STM32F427

Текущая проверка PR #1 (2026-11-16): `mvn -ntp clean verify` с OpenJDK 17.0.21,
LLVM 23.1.5 и QEMU 11.1.3 — **271 passed, 0 failures/errors/skips**, BUILD SUCCESS.
В число входят четыре новых POSIX-теста `ArtifactPublisherTest` для прав
публикуемых артефактов. Физическая плата STM32F427 по-прежнему не проверялась.

Самостоятельные control-программы (R-CONTROL-EXAMPLES-1 / T-40): восемь
программ выполнены на QEMU 6.2, включая четыре нормальных возврата и четыре
ожидаемых ошибки 20/21. Параметризованный `ControlExamplesTest`: 8 passed.
Полный clean verify в WSL с LLVM 23.1.6: **264 passed, 0 failures/errors/skips**;
два Python-теста фиксируют обработку состояний QEMU `3 → 4` и 2. Результаты —
в [examples/results/legacy-control-builtins.md](../examples/results/legacy-control-builtins.md).

Шесть control-builtins (R-CONTROL-BUILTINS-1 / T-39): `ControlBuiltinTest` (6)
и `ControlExecutionTest` (4). Полный `mvnw clean verify` 2026-11-12 в WSL с
OpenJDK 17 / LLVM 23.1.6 / QEMU 6.2: **256 passed, 0 failures/errors/skips**,
BUILD SUCCESS, JAR собран. Новые тесты проверяют арность/типы/void/const,
terminal-flow в ветвях и for-init/step, borrow после терминатора, прямые,
транзитивные, рекурсивные и импортированные IRQ-эффекты; безопасные save-state
helpers и инвалидирование доказательства при aliases/переприсваивании.
Host O0/O2 проверяет коды20/21 и for; ARM O0/O2 — PRIMASK, dsb/isb и сохранение
обычных loads через compiler-барьеры. QEMU — вложенные ручные маски, отложенный
SysTick, выход из critical, ошибки20/21 и маску непосредственно перед BKPT.
Flash ELF/BIN собран. Физическая плата не проверялась.

Поимённый QEMU-прогон всех 17 standalone-примеров, четырёх отрицательных
примеров и пяти модулей: [examples/results/legacy-qemu.md](../examples/results/legacy-qemu.md).
Периферийные сценарии наблюдались, но не подтверждены как аппаратный PASS.

Прогон 2026-11-12 в WSL Ubuntu 22.04: `mvnw clean verify` с OpenJDK 17,
LLVM 23.1.6 и QEMU 6.2 — **246 passed, 0 failures/errors/skips**, BUILD SUCCESS.
Новые примеры `examples/language` проверяют вычисления на хосте при O0/O2 и
отрицательные диагностики; существующие ARM/QEMU-тесты выполнены. Физическая
плата не проверялась. QMP probe допускает закрытие соединения после `quit`,
проверяя успешное завершение QEMU.

Modules/Imports (R-MODULE-1 / T-37): ModuleFrontendTest (4), ModuleCheckerTest
(17), ModuleCliTest (2), ModuleExecutionTest (6). Initial integration **46 passed /
0 failures/errors/skips** (28 new tests plus 18 const/enum/ISR regressions); one more
filesystem identity/IRQ regression added before full verify. Covers rooted dotted
imports/aliases, pub qualified functions/const/static/types/constructors/variants,
privacy and exposed types, namespace isolation, graph cycles/diamonds, shared storage,
nominal identity, lexical scopes/alias shadowing, imported const/dimensions, entry,
borrow return regions and dangling errors, imported UTF8/BOM/CRLF CLI positions.
Host O0/O2 normal and negative/upper bounds paths; ARM flash ELF/BIN; QEMU cross-module
aggregates/refs/slices/const/for/switch/size_of/addr_of, private nested-module ISR with
critical restoration, and imported static bounds error10. Installed LLVM/QEMU reused.
No physical STM32 test. Logs: target/modules-focused.log, modules-integration.log,
modules-verify.log. Old expectations updated for pub const/general stdlib, missing
ordinary module and UNKNOWN_MODULE when using an alias that was never imported.
Final offline Maven verify: **244 passed, 0 failures/errors, 0 skipped**, BUILD
SUCCESS; all **29 new module tests** passed, grammar/scalar/checker main checks
passed, JAR built. LLVM23.1.5/QEMU11.1.0 reused. Prior compiler tests preserved.

Builtin addr_of (R-ADDR-1 / T-36): AddrOfFrontendTest (2), AddrOfCheckerTest (8),
AddrOfExecutionTest (6). Focused **16 passed / 0 failures/errors / 0 skipped**.
Covers UTF8 spans, builtin syntax, lvalues/arity/u32 typing, const/temporary/slice
rejection, non-constant contexts, static/nested aggregate addressing, nonmoving
reference storage, moved/blocked pointee paths, index evaluation and existing loans.
Host O0/O2 compares C offsetof, padded stride, non-copying reference paths, call
effects and negative/upper index error10. ARM flash ELF/BIN; QEMU actual32 volatile
roundtrips, thin/slice descriptor addresses, ARM C offsets, critical return/PRIMASK,
and dynamic address-index error10. Host64 raw truncated pointers are not dereferenced.
Integer address provenance is not tracked (user-approved low-level contract).
No physical board test. Logs: compiler/target/addr-integration.log, addr-verify.log.
Final offline Maven verify: **215 passed / 0 failures/errors / 0 skipped**, BUILD
SUCCESS; grammar/scalar/checker main checks passed and JAR built. Existing installed
LLVM 23.1.5 and QEMU 11.1.0 reused; no downloads.

Обозначения: **авто** — проверка в `mvnw verify` при доступных инструментах, **сборка** — компиляция/линковка без запуска на плате, **стенд** — требуется реальный STM32F427 и наблюдение. QEMU подтверждает процессорный код и SRAM, но не состояние GPIO или сигналы платных шин. `LUCH_LLVM_BIN` и `LUCH_QEMU` нужны для аппаратно-ориентированных автоматических тестов; без них JUnit сообщает `skipped`.

Прогон 2026-11-10 с LLVM 23.1.5 и QEMU 11.1.0: 80 JUnit-тестов прошли без ошибок и пропусков; проверки grammar, scalar и checker также прошли. Образы F427 и F405 — 32-битные ARM ELF/BIN. Физические прошивки ниже собраны, но на плате в этой сессии не запускались.

| Пункт пользовательского ТЗ | Покрытие и ограничения | Дальнейшая работа |
|---|---|---|
| Целые 8/16/32, перенос, деление и остаток на ноль | `CoreExecutionTest`, `LlvmEmitterTest`, `ScalarTests`: auto, включая QEMU и случай MIN/-1 | Физический Cortex-M: T-21 |
| `float`, аппаратный FPU | `FloatFirmwareTest`: binary32, операции и сравнения, отрицательный ноль, NaN/Inf, субнормальные числа, округление, вызовы и static в QEMU; ARM-ассемблер проверяет инструкции `v*.f32` | Физический Cortex-M: T-27 / R-FLOAT-1 |
| `double` | Пользователь уточнил не добавлять; Cortex-M4F FPU не является аппаратным double | Не входит в текущий язык |
| Рекурсия и стек | `CoreExecutionTest`: ограниченная рекурсия и вложенные вызовы в QEMU; это не тест обнаружения переполнения | T-24 |
| Цикл `for` | `ForFrontendTest`, `ForCheckerTest`, `ForLoopTest` и отдельный сценарий `CriticalSectionTest`: заголовки, byte spans, scope/shadowing, bool/flow, entry-only alloca и порядок восстановления PRIMASK в IR. После установки LLVM/QEMU 2026-11-11 Host O0/O2, ARM O0/O2 и QEMU for-сценарий выполнены: целевые запуски 5 + 1 passed, 0 failed/skipped | T-29, R-FOR-1; физическая плата не проверена |
| Куча | Действующий язык не предусматривает динамическое выделение памяти | T-26 при изменении контракта |
| `static`, `.data`, `.bss` | `ScalarStaticTest`: скалярные статические значения, ELF и QEMU; flash startup и фактический стенд отдельно | T-22 |
| Глобальные скалярные `const` | `ConstFrontendTest` (3), `ConstCheckerTest` (7), `ConstExecutionTest` (5): 15 passed. Типы, ranges/operators, spans, scope/shadowing, forward refs/DAG/цепочка 1200 const, циклы и запрещённые initializer forms. Host O0/O2, ARM flash ELF/BIN и исполнение QEMU со static initializer из const; const не имеет storage в IR | T-30, R-CONST-1. Pub/imported const, составные значения и новые builtins не входят в срез; физическая плата не проверена |
| `switch` и `enum` | `SwitchFrontendTest` (3), `SwitchCheckerTest` (6), `EnumCheckerTest` (4), `SwitchExecutionTest` (5): 18 passed. Bool/int/enum, const labels, `_`, coverage, duplicates, no fallthrough, scope/return/loop targets, selector once, enum aliases/casts. Host O0/O2, ARM flash ELF/BIN, QEMU PRIMASK normal/break/continue/return; alloca только в entry | T-31, R-SWITCH-1. Общие module imports и физическая плата не проверены/не добавлены |
| Размер BIN и DCE | `FirmwareSizeTest`: разница образов с недостижимой функцией и проверка символов; числового универсального бюджета ТЗ не задаёт | Тестировать конкретные бюджеты по профилю |
| MMIO и volatile | `VolatileBuiltinTest`, `VolatileSemanticsTest`: IR/ARM `-O2`, SRAM и fault в QEMU | Физические регистры — отдельные тесты ниже |
| ISR и exception return | `LanguageInterruptTest` и `LanguageInterruptContextTest`: ограниченный импорт `stdlib.Irq`, негативные случаи, ISR на Луче с вызовом и FPU, сохранение контекста и возврат в поток в QEMU. Профильные векторы и ABI проверяются отдельно; физические IRQ и все варианты вложенности остаются отдельной работой | T-23 и T-6 |
| Атомики `LDREX`/`STREX` | `atomic_u32` и `AtomicU32Test`: проверка ARM-кода, `seq_cst`, ошибок типов и обновления общей переменной ISR/main в QEMU. DMA/MMIO не входят в контракт; прерывание точно между LDREX/STREX и физическая плата не проверены | T-28 |
| Критические секции | `CriticalSectionTest`: вложенность и пути выхода, инструкции PRIMASK, QEMU; ISR/effect-анализ и физический тест отдельно | T-14 |
| Inline asm языка | Пользователь оставил отдельным предложением; тестовый C/asm harness не считается поддержкой asm в языке | T-26 |
| GPIO blinky и button | Отдельные исходники `examples/hardware-tests/blinky` и `button`; auto: компиляция/линковка, стенд не проверен. Номинальные задержки требуют измерения | T-25, процедура в examples README |
| GPIO EXTI | `exti15-irq`: программа с языковым ISR и встроенной кнопкой PC15, проверена сборка и вектор, реальный фронт не проверен | T-23, T-25 |
| TIM 1 мс / PWM / input capture | `tim6-irq`, `tim2-pwm` и `tim2-input-capture`: отдельные прошивки с измеримыми исходами и автоматической ARM-сборкой; сигналы и доступность PA0 физически не подтверждены | T-23, T-25 |
| USART loopback polling | `examples/hardware-tests/uart6-loopback`: тест восьми байтов, не строк; собран, физическая изоляция FT2232 и стендовая проверка обязательны | T-25 |
| USART IRQ/DMA и строки | `uart6-interrupt`: восемь байтов через языковой ISR; `uart6-dma`: отдельный linker profile и резервированные SRAM-буферы, ELF и стек проверяются. Host-модели проверяют 9 сценариев IRQ и 16 DMA; физический loopback не проверен, строки и общий DMA API отсутствуют | T-23, T-25 |
| SPI/display/flash | `spi-jedec`: неразрушающее чтение ID внешней W25Q128JV; host-модель проверяет успешный обмен и ошибки, ARM-образ собран. Подключение и максимальная частота физически не проверены | T-25, процедура `spi-jedec/README.md` |
| I²C датчик и NACK | `examples/hardware-tests/i2c-identity`: сборка, таймауты и отдельные коды ошибок; частота рассчитана, стенд/анализатор не проверены | T-25, примечания ES0206 в examples README |

Файлы физических процедур, электрические ограничения и команды сборки — в [examples/hardware-tests/README.md](../examples/hardware-tests/README.md). Исходники требований `docs/` остаются неизменёнными; разрешённое пользователем расширение `float` описано отдельно в `../../specs/2026-11-10-float32.md`.

Прогон 2026-11-11 в Windows с JDK 17.0.9: `mvnw verify -Dkotlin.compiler.daemon=false` — BUILD SUCCESS, 93 JUnit-теста: **49 passed, 0 failures/errors, 44 skipped**; grammar/scalar/checker main-проверки прошли. Из 13 новых тестов for: **9 passed, 4 skipped** (Host O0/O2, ARM и QEMU). Clang в PATH и LUCH_LLVM_BIN/LUCH_QEMU отсутствуют; это не повторение полного LLVM/QEMU-прогона выше. `pom.xml` и версии зависимостей не менялись.

Позднее 2026-11-11 установлены LLVM 23.1.5 и QEMU 11.1.0; четыре skipped for-теста выполнены успешно. `ForLoopTest`: **5 passed, 0 failures/errors, 0 skipped**; `CriticalSectionTest#QEMU*for*`: **1 passed, 0 failures/errors, 0 skipped**. Первый sandbox-run Host имел два failures из-за permission denied при записи EXE; повтор вне sandbox прошёл без изменения языка. Полный verify с инструментами не повторялся, поэтому итог 49/44 выше остаётся историческим. Подробности: tasks/T-29.md.

Итог после добавления global const 2026-11-11: полный offline `mvnw verify -Dkotlin.compiler.daemon=false` с установленными LLVM 23.1.5/QEMU 11.1.0 — **108 passed, 0 failures/errors, 0 skipped**, BUILD SUCCESS. Grammar/scalar/checker main-проверки прошли, JAR собран. Перед ним focused integration const/for/static: 44 passed, 0 failed/skipped. Все прежние for-тесты прошли; результаты выше сохранены как история. Лог: compiler/target/const-verify.log, T-30.

Итог после switch/enum 2026-11-11: offline verify с теми же LLVM 23.1.5/QEMU 11.1.0 — **126 passed, 0 failures/errors, 0 skipped**, BUILD SUCCESS; grammar/scalar/checker main-проверки прошли, JAR собран. Focused integration: 49 passed / 0 failed/skipped. Новые tests: 18. Лог compiler/target/switch-verify.log. Поддержаны локальные enum и тип/значения существующего stdlib.Irq import; произвольные modules остаются отдельной задачей.

Fixed-size arrays (R-ARRAY-1 / T-32): ArrayFrontendTest (3), ArrayCheckerTest (6), ArrayExecutionTest (7): focused **16 passed, 0 failures/errors, 0 skipped**. Const-expression dimensions/forward references/cycles, shape/types/lvalues, inline copies including subarrays and parameters/return, repeat side effects, integer bounds, entry-only alloca. LLVM Host O0/O2 (normal + seven error-10 paths each), ARM flash ELF/BIN and three QEMU scenarios (normal/critical return+loop exits, signed negative read, unsigned large write). Struct/str/module/ref/slice contexts and physical hardware are not covered. Initial full verify found one obsolete negative const-array parser expectation; updated to positive AST assertions plus a negative unsized-array case; final offline verify: **142 passed, 0 failures/errors, 0 skipped**, BUILD SUCCESS; grammar/scalar/checker checks passed, JAR built. Log: compiler/target/arrays-verify.log.

Structs (R-STRUCT-1 / T-33): StructFrontendTest (4), StructCheckerTest (8), StructExecutionTest (6), focused **18 passed / 0 failures/errors/skips**. Covers UTF8 spans, documented field forms and brace ambiguity; exact field sets/types/nominality; direct/indirect/array recursion; const projection/dependencies; writable roots; public/private field types. Layout metadata and native LLVM GEP size/offsets compared against C sizeof/offsetof at Host O0/O2; ARM flash ELF/BIN, QEMU layout/copy/critical return+loop exits and array-field bounds error 10. Final offline Maven verify: **160 passed / 0 failures/errors/skips**, BUILD SUCCESS; grammar/scalar/checker main checks passed, JAR built. Log compiler/target/struct-verify.log. No physical board evidence.

Builtin size_of (R-SIZEOF-1 / T-34): SizeOfFrontendTest (2), SizeOfCheckerTest (7), SizeOfExecutionTest (5): focused **14 passed / 0 failures/errors/skips**. Existing syntax/spans, exactly one lvalue, rvalue/const rejection, u32 typing, nested aggregate padding, forward static/const dependencies and cycles, range checking, shadowing and atomic layout without value access. Host O0/O2 compares all scalar/enum layouts and nested Struct/Array sizes to C sizeof and native LLVM GEP size; ARM flash ELF/BIN and QEMU compare ARM C sizes, suppress dynamic/volatile operand effects and restore PRIMASK after critical return. Final offline Maven verify: **174 passed / 0 failures/errors/skips**, BUILD SUCCESS; grammar/scalar/checker main checks passed, JAR built. Log compiler/target/sizeof-verify.log. No physical board test.

References/Slices/Borrowing (R-REF-1 / T-35): ReferenceFrontendTest (3), ReferenceCheckerTest (15), ReferenceExecutionTest (7): **25 passed / 0 failures/errors/skips** in final full offline Maven verify, **199 passed / 0 failures/errors/skips**, BUILD SUCCESS. Grammar/scalar/checker main checks passed; JAR built. Tests cover shared copy/mutable move, reinitialization/rebind, lexical shadowing, field separation and array-wide regions, partial/returned/copied reborrow, local/by-value-param escape, recursive return provenance, branch joins/backedges/continue/break, redundant wildcard reachability, clarified header temporary lifetime and invalid reference storage. Host O0/O2 normal plus seven runtime bounds scenarios each; ARM flash ELF/BIN; three QEMU probes for normal+ARM C pointer/slice ABI sizes 4/8+critical return/loop exits, signed negative range and slice index upper bound (error 10). Host native pointer ABI is only a functional oracle. No physical board test. Log compiler/target/references-verify.log. Two obsolete parser rejections updated, semantic rejections retained. Conservative CFG analysis does not prove arbitrary runtime condition correlations.
