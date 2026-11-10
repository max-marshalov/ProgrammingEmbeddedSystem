# Переменные, scopes и граница scalar P1

Исследовано 2026-10-29 для R-DEBUG-1, разделов 2, 8, 12–13; приёмка D11–D15 и D19. Рекомендация — сначала доказать достоверность ограниченного O0 scalar profile, отдельно установив семантику видимости «луча». Metadata не должна подменять правила языка удобными предположениями отладчика.

## Четыре независимых свойства

Для каждой переменной нужно различать исходное имя, идентичность декларации, область доступности и текущее location/value. Два let с именем x — разные объекты семантики, даже если backend повторно использовал один slot. Напротив, одна переменная может менять регистр или стековый адрес по диапазонам PC. DWARF описывает меняющееся размещение через locations и lists; при недостоверном location значение должно стать недоступным, а не продолжать читаться из старого регистра. [DWARF4, §2.6](https://dwarfstd.org/doc/DWARF4.pdf), [LLVM instruction referencing](https://llvm.org/docs/InstrRefDebugInfo.html).

Поэтому предлагаю устойчивый `DeclarationId`, отдельный от строки имени и AST address. Semantic analysis назначает тип и привязку каждого use, lowering переносит идентичность, debug emitter ссылается на правильный descriptor. Даже идеальный DWARF verifier не заметит, что frontend выбрал неверный одноимённый объект; это задача semantic tests и GDB expectations, согласованных между собой.

## Обязательное scalar представление

В P1 включаются шесть целочисленных типов и bool из [снимка языка, §§2.1/2.6](../inputs/gdb/second-steps/docs/language_spec.md). Их metadata описывает исходный размер и signedness; physical storage проверяется отдельно. DWARF base-type encodings различают signed, unsigned и boolean, а LLVM позволяет задать размер в `DIBasicType`. [DWARF5, §5.1](https://dwarfstd.org/doc/DWARF5.pdf), [LLVM type metadata](https://llvm.org/docs/LangRef.html#dibasictype).

| Семейство | Обязательная проверка |
|---|---|
| i8/i16/i32 | Минус один, минимум, максимум и корректное отображение знака |
| u8/u16/u32 | Ноль, максимум, значение с установленным старшим битом |
| bool | false/true и однобайтный объект в памяти |
| параметр | Локальная копия, изменение которой не меняет caller argument |
| let/static | Правильный объект, scope и адрес/значение, не совпавший случайно global |

Локальный C-контроль дал [metadata `_Bool` размером 8 бит](../experiments/gdb/artifacts/full.ll), а global FLAG имеет IR storage i8. Это конкретное наблюдение Clang22/ARM; оно поддерживает необходимость различать memory representation и возможное SSA i1, но не доказывает реализацию bool «луча». Enum, массивы, struct, str и source const не включаются в scalar P1 и не отображаются фиктивными integers.

## Stack slots и достоверность значений

Первым implementation choice рекомендую стабильные O0 stack slots, если существующий compiler ещё не поддерживает полноценное SSA tracking. Declare record получает адрес slot; value record — непосредственное значение. Не следует превращать debug-переменные в volatile: это другая семантика и другой набор ограничений оптимизации. Backend остаётся владельцем физического размещения и PC ranges; frontend не фиксирует окончательные machine registers. [LLVM source debugging](https://llvm.org/docs/SourceLevelDebugging.html).

После помещения параметра из входного регистра в slot первоначальный регистр может быть перезаписан. Предлагаемый D15 проверяет supported checkpoints до и после такого перехода по фактическим инструкциям. Если первая версия гарантирует значение только после завершённого prologue, это надо явно записать, а не показывать старое значение на всех PC. Присутствие stack slot не доказывает lifetime: до инициализации его байты ещё не являются значением исходной переменной.

## Shadowing: обнаруженный пробел контракта

Снимок языка, §3.2, разрешает повторный let в том же блоке, изменение типа при затенении и отдельную for-init область. Однако фраза о видимости с точки объявления не определяет однозначно разрешение x в `let x: i32 = x + 1;`. Первоначальный R-DEBUG-1 считал видимость новой переменной начинающейся после initializer. Это было проектным предположением, а не подтверждённой семантикой. До такого теста G0 должен получить решение владельца языка либо фактический semantic contract compiler.

Базовая приёмка использует недвусмысленное затенение: первый x инициализирован константой; второй x другого типа — другой константой. Проверяются checkpoints перед второй декларацией и после её завершения. Отдельно nested block должен восстанавливать внешний x, а for-init исчезать после цикла. Только после определения initializer binding добавляется различающий тест со ссылкой на прежний x; ожидаемый результат берётся из semantic contract, не из потребностей GDB.

DWARF4 допускает `DW_AT_start_scope`, когда область объекта начинается внутри охватывающего блока. LLVM имеет lexical-block descriptors; synthetic scopes могут выразить остаток исходного блока. Эти механизмы полезны, но не выбирают правила языка и не гарантируют конкретный name lookup GDB. Scope encoding нужно проверить на принятом backend и debugger, включая ситуацию, когда два одноимённых objects физически ещё существуют. [DWARF4, §4.1 item 11](https://dwarfstd.org/doc/DWARF4.pdf), [LLVM lexical blocks](https://llvm.org/docs/LangRef.html#dilexicalblock).

## Рабочий язык GDB и имена

DW_LANG сообщает язык compilation unit; это не установка нового parser. GDB предоставляет ограниченный minimal для неподдержанных языков и выбирает working language по контексту. C-совместимый scalar profile может быть практичным кандидатом, однако сам код C99 не доказывает ни ABI-совместимость, ни правильность saturating expressions, `as` или `@builtins`. [GDB unsupported languages](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Unsupported-Languages.html), [automatic language selection](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Automatically.html).

Рекомендую обещать только проверенные простые имена, отображение scalar values и документированный синтаксис команд. Для проверки различать source name и linkage symbol, подтверждать `show language`/`info source`, тип и scope. Публичный и приватный globals одного basename не должны случайно удовлетворять assertion о local. GDB предоставляет inspection scopes и symbols; использовать эти данные рядом с числом, а не ограничиваться `print x == expected`. [GDB symbols](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Symbols.html).

Есть конкретный compatibility edge: [список ключевых слов «луча», §1.1](../inputs/gdb/second-steps/docs/language_spec.md) не резервирует C-имена `auto` и `long`. Поэтому даже допустимое простое имя может встретиться с C parser отладчика. В P1 fixture нужны local/global/function с такими именами. Следует проверить quoting, file-qualified name или symbol lookup API и зафиксировать работающую форму; если обход не поддержан, требуется явная compatibility-диагностика. Нельзя переименовывать пользовательские identifiers ради теста или обещать, что всякое имя работает без quoting. Такие проверки сейчас не выполнены.

## Постусловия и статус

Предлагаемый P1 oracle связывает marker, frame, declaration identity, ожидаемый тип и значение. На `increment.return` должны совпасть x=10 и bumped=11; в caller worker сохраняются его собственные locals. После продолжения старые values/handles инвалидируются, а выбор нового frame повторно определяет scope. Сначала тестируются живые scalars на понятных O0 checkpoints, затем boundaries и отказ чтения вышедшей из области переменной.

Для заявленного full недоступный живой scalar на обязательном checkpoint — FAIL, а не скрытый downgrade к line. На неподдержанном prologue PC допускается честная unavailable-диагностика. Отдельные negative fixtures проверяют неправильный scope, конфликтующие parameter descriptors и утерянное location; LLVM verifier даёт структурную защиту, а ожидаемые semantic values проверяет GDB. [LLVM verifier source](https://llvm.org/doxygen/Verifier_8cpp_source.html).

Сейчас ARM-capable GDB на PATH не найден, compiler «луча» отсутствует, а показанные Clang22 controls не являются P1-приёмкой. Решение имеет высокую уверенность в разделении ответственности и среднюю в конкретном compatibility profile. Его нужно пересмотреть, если semantic contract выберет другую initializer binding, GDB неверно интерпретирует encoding scopes или выбранный backend не сохраняет обязательные locations.
