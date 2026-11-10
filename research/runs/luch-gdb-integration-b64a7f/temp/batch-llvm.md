# LLVM/DWARF width sweep

Прочитаны релевантные разделы 18 различных первичных страниц, созданы карточки `hpr-llvm-01`–`hpr-llvm-18` и 36 claims. Реестр, URL, связи Q/разделов/D-ID и неудачные обращения: [batch-llvm.json](batch-llvm.json). Страницы LLVM/Clang/doxygen составляют одну организационную группу, DWARF committee — другую; число страниц не выдаётся за число независимых подтверждений.

## Выводы для R-DEBUG-1

1. Выбор native DIBuilder, C API или textual IR должен следовать существующему backend. Current doxygen обозначен **LLVM 24.0.0git**: опубликованные API не доказывают совместимость планируемого 23.1. Код bindings и serialized IR требуется проверить на установленной сборке. [DIBuilder](https://llvm.org/doxygen/classllvm_1_1DIBuilder.html), [C API](https://llvm.org/doxygen/group__LLVMCCoreDebugInfo.html).
2. `#dbg_declare` описывает адрес объекта, `#dbg_value` — его значение. Нельзя совместить records и legacy intrinsic format в одном module. В O0 стабильные slots — защищаемый первый этап; они не заменяют проверку scopes и PC-based locations. [LLVM source debugging](https://llvm.org/docs/SourceLevelDebugging.html).
3. Из имени `LineTablesOnly` нельзя вывести отказ P0: Clang документирует stack traces с function/file/line без locals/params. Текущая спецификация правильно требует поведенческий тест; формулировать это как совместимость, а не как общий запрет line-tables-only. [Clang manual](https://clang.llvm.org/docs/UsersManual.html#controlling-debug-information).
4. Shadowing не сводится к имени и одному AST block. DWARF4 §4.1 item 11 допускает `DW_AT_start_scope` для объекта, чья область начинается посреди блока; synthetic lexical scopes остаются вариантом frontend encoding. Отдельный DeclarationId и проверка initializer со старой переменной необходимы независимо от выбранного encoding. [DWARF4](https://dwarfstd.org/doc/DWARF4.pdf), [LLVM lexical blocks](https://llvm.org/docs/LangRef.html#dilexicalblock).
5. Текущие страницы **AssignmentTracking** и **SourceLevelDebugging** показывают различающиеся варианты сигнатуры `#dbg_assign` и примерного порядка аргументов. Это конкретный повод не копировать web syntax: установить syntax/API по версии и прогнать parser/verifier на минимальном IR. Корректная точка входа документа: [AssignmentTracking.html](https://llvm.org/docs/AssignmentTracking.html), а `DebugInfoAssignmentTracking.html` недоступен.
6. `llvm-dwarfdump --verify` проверяет структуру; debugify — сохранение synthetic или original DI в соответствующем режиме. Ни то ни другое не доказывает ожидаемые source names/values/steps. D11–D15 должны проверять отладчик по manifest expectations. [Dwarfdump](https://llvm.org/docs/CommandGuide/llvm-dwarfdump.html), [debugify guide](https://llvm.org/docs/HowToUpdateDebugInfo.html).
7. `is_stmt` — рекомендуемая позиция остановки, а source attribution может быть шире. Key Instructions полезен как исследование следующих этапов, но не обязательная зависимость начального O0-профиля. Не улучшать шаги вставкой runtime инструкций. [Key Instructions](https://llvm.org/docs/KeyInstructionsDebugInfo.html).
8. Поддержанный код языка DWARF и expression parser GDB — разные интерфейсы. `DW_LANG_C99` зарегистрирован, но это не доказательство семантической C-совместимости «луча». Профиль scalar compatibility остаётся проверяемым решением с открытым gate. [Реестр](https://dwarfstd.org/languages.html).

## Проверки для глубинного этапа

- Минимальный IR с одной `i32` alloca + record, затем тот же fixture для signed/unsigned widths и bool storage; parser/verifier → final DWARF → GDB.
- Повторный `let x` в одном блоке с другим типом и initializer, читающим прежний x; проверка scope до и после контрольной строки.
- Параметр, перенесённый из регистра в stack slot: выбрать PC до/после store и проверить supported range, не требовать достоверного значения на всех prologue PCs.
- Негативный IR без call-site `!dbg`, конфликтующий parameter descriptor и неправильный scope; проверить явную debug-info failure policy.

Это предложенные эксперименты, не выполненные испытания. Доступные источники достаточны для дизайна, но не закрывают локальные version/target gates.
