# Исходные координаты и LLVM debug emitter

Исследовано 2026-10-29 для R-DEBUG-1, разделов 3–8 и 13; приёмка D02, D04, D10, D11, D15, D19. Это решение по проектированию с локальными контрольными наблюдениями, не отчёт о работающем компиляторе «луча».

## Выбранная граница реализации

Рекомендую один SourceManager, один перенос происхождения через frontend и один LLVM debug emitter. SourceManager владеет immutable bytes и переводом координат; семантика сообщает идентичность объектов и scopes; emitter описывает их средствами уже выбранного LLVM интерфейса. Конечные адреса, регистры и стек определяет backend. Такой раздел ответственности сохраняет диагностику и отладку согласованными и позволяет проверять ошибки координат до появления GDB. LLVM предоставляет metadata для исходных объектов и locations; способы интеграции не требуют нового отладочного runtime. [LLVM debug model](https://llvm.org/docs/SourceLevelDebugging.html).

В main compiler не найден. Поэтому имена SourceManager/DebugInfoEmitter — предлагаемые роли, а не существующие Kotlin-классы. На G0 сначала требуется карта фактических parser, AST, IR, codegen и tool invocation. Выбор textual IR, C API или native DIBuilder должен следовать обнаруженной архитектуре. Подключать JNI только ради воспроизведения C++ tutorial не требуется: существующий текстовый emitter может сериализовать те же metadata, если его результат проверяется установленным LLVM. [DIBuilder API](https://llvm.org/doxygen/classllvm_1_1DIBuilder.html), [C API](https://llvm.org/doxygen/group__LLVMCCoreDebugInfo.html).

## Координаты: три разных индекса

Уточнение от проверки корпуса: минимальная record/API поверхность проверена на [DebugInfo.h тега llvmorg-23.1.0](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/include/llvm-c/DebugInfo.h) и [документации того же тега](https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/docs/SourceLevelDebugging.md). Declare/DbgValue record insertion и new-format precondition документированы; фактическое экспонирование binding, parser/verifier и codegen этой версии не запускались. Пример current `#dbg_assign` не становится version-pinned рецептом из-за этого уточнения.

Для JVM особенно опасна не арифметика строк, а неявная смена единицы измерения. Современный ANTLR CodePointCharStream индексирует Unicode code points; Kotlin Char представляет UTF-16 unit. Token start/stop относятся к входному потоку, stop включителен, а отдельные optional indices могут отсутствовать. Байтовое смещение UTF-8 нельзя получать простым присваиванием token index. [ANTLR stream](https://www.antlr.org/api/Java/org/antlr/v4/runtime/CodePointCharStream.html), [Token API](https://www.antlr.org/api/Java/org/antlr/v4/runtime/Token.html), [Kotlin Char](https://kotlinlang.org/docs/characters.html).

Предлагаемый контракт: при чтении файла сохранить исходные UTF-8 bytes, определить политику ошибок декодирования и построить таблицу переходов для реально выбранного CharStream. Дальше AST/HIR хранит только `SourceSpan(fileId, beginByte, endByte)`; обе границы должны попадать на допустимые границы исходного текста. CRLF учитывается как один перевод строки, а содержимое после создания таблиц не нормализуется. EOF получает пустой span в конце файла; synthetic token хранит явное происхождение и не выдаётся за реальный текст.

Локальная [reference-model проверка](../experiments/gdb/source-coordinates-result.json) использует кириллицу, non-BMP emoji, CRLF и отсутствие последнего newline. Она получила:

| Токен | Code-point start | UTF-16 start | UTF-8 span | Строка |
|---|---:|---:|---|---:|
| let | 18 | 19 | [31,34) | 2 |
| return | 35 | 36 | [48,54) | 3 |

Длина файла — 55 байт, поэтому ожидаемый EOF span — `[55,55)`. Это наблюдение Python-модели, не тест ANTLR runtime или Kotlin frontend. При реализации тот же набор нужно пропустить через настоящие tokens и проверить обе границы каждого span. Полезно добавить пустой файл, один emoji перед оператором, последнюю строку без newline и восстановленный parser token с отсутствующими indices.

## Происхождение instructions и пути

Предлагаю передавать origin как данные каждого исполняемого узла: statement, call, condition, return и runtime check. При lowering сохранять объяснимую исходную операцию; у compiler-generated действий использовать явно выбранное отсутствие пользовательской позиции. Mutable builder location необходимо очищать при входе в служебную генерацию, иначе startup или копирование случайно наследуют последнюю строку. Для transforms нужны правила preserve/merge/drop, а не безусловное копирование metadata. [LLVM pass-author guide](https://llvm.org/docs/HowToUpdateDebugInfo.html).

Пустые строки не получают инструкции ради breakpoint. Отдельно проверяются source attribution и рекомендуемая остановка: наличие location у инструкции не гарантирует удобный `step`. Улучшения наподобие Key Instructions можно изучать позже; первый O0-профиль должен доказывать собственные checkpoints. [Key Instructions](https://llvm.org/docs/KeyInstructionsDebugInfo.html).

`DIFile` должен сохранять логический путь пользовательского `.luch`, а compile directory — воспроизводимую основу поиска. Basename недостаточен для двух модулей из разных каталогов. Рекомендуемый тест переносит дерево исходников, добавляет prefix substitution и проверяет тот же marker, а не только успешное открытие файла. [GDB source paths](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Source-Path.html).

## Формат metadata и фактические режимы

Минимальный emitter описывает compile unit, files, subprograms, locations и scopes; full добавляет types, globals и variable records. Следует выбрать один поддержанный формат records/intrinsics для module. Текущие справочники показывают изменяющиеся API, поэтому version lock и parser/verifier важнее копирования сигнатур с сайта. В частности, страницы [SourceLevelDebugging](https://llvm.org/docs/SourceLevelDebugging.html) и [AssignmentTracking](https://llvm.org/docs/AssignmentTracking.html) показывают различающийся порядок аргументов `#dbg_assign`. Это повод проверить грамматику выбранной версии, а не объявить неисправным LLVM.

Контроль Clang 22.1.7 действительно сгенерировал ARM IR, assembly и объекты. В [результате эксперимента](../experiments/gdb/clang-arm-result.json) последовательность `-gdwarf-4 -gline-tables-only` дала LineTablesOnly и ноль local-variable descriptors; обратный порядок дал FullDebug и семь descriptors. Политика Clang учитывает порядок debug options, поэтому build driver должен сохранять argv и проверять output mode. [Clang manual](https://clang.llvm.org/docs/UsersManual.html#controlling-debug-information).

В [реальном full.ll](../experiments/gdb/artifacts/full.ll) присутствуют module flags `Dwarf Version = 4`, `Debug Info Version = 3`, `llvm.dbg.cu` и records. Эти значения наблюдались у данного Clang22; они не разрешают автоматически назначить такой же binding API проектному LLVM23. Для language-specific IR нужно подтвердить flags и metadata version по принятой сборке. Режим line способен содержать функции и строки без locals; принимать P0 следует по поведению, а не запрещать LineTablesOnly по названию.

## Проверяемые постусловия

G0 должен завершаться наблюдаемыми capability assertions: выбранный LLVM принимает minimal IR, metadata проходит проверку, режимы различимы по output, GDB действительно поддерживает ARM. Локальный [аудит инструментов](../experiments/gdb/tool-capabilities-result.json) обнаружил GDB17.2 для x86: попытка выбрать ARM сообщила ошибку, хотя итоговый process exit code остался нулём. Поэтому одного exit status недостаточно; runner обязан проверять результат каждой обязательной операции.

Приёмка разделяется: frontend span tests; проверка origin после lowering; IR/debug-info verifier; итоговый ELF и line ranges; затем настоящий source breakpoint. `llvm-dwarfdump --verify` проверяет структуру, а debugify проверяет сохранность metadata в своём режиме; они дополняют пользовательские expectations, но не доказывают соответствие строки выполняемой программе. [Dwarfdump](https://llvm.org/docs/CommandGuide/llvm-dwarfdump.html), [debugify](https://llvm.org/docs/HowToUpdateDebugInfo.html).

Решение считается переносимым только после повторения на реальном compiler и закреплённом toolchain. Сейчас подтверждены reference coordinate model и Clang22 controls; final ELF, source GDB session, QEMU и STM32 в этом исследовании не проверялись.
