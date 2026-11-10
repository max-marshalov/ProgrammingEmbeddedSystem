---
title: "Compiler scope and capability truth for scalar P1"
id: interim-compiler-scope-capabilities
tags: [luch-gdb-integration-b64a7f, locus-compiler-scope-capabilities]
created: 2026-10-29T00:00:00Z
type: interim
status: review
---

# Compiler scope and capability truth

Локус score 30, дополнительный source budget 14. Новые источники не добавлялись: повторно открыты нормативные разделы уже имеющихся ANTLR/Kotlin, LLVM, DWARF и GDB страниц. Исследование углублено за счёт сопоставления этих механизмов с реальными Clang22 controls и текстом языкового контракта.

## Что действительно установлено

ANTLR code-point indices, Kotlin UTF-16 и UTF-8 offsets различаются. Предлагаемый SourceManager должен сохранять оригинальные bytes, явно переводить индексы фактического stream и выделять EOF/synthetic spans. [ANTLR](https://www.antlr.org/api/Java/org/antlr/v4/runtime/CodePointCharStream.html), [Token](https://www.antlr.org/api/Java/org/antlr/v4/runtime/Token.html), [Kotlin](https://kotlinlang.org/docs/characters.html). Локальный reference model подтвердил различие offsets на CRLF/non-BMP примере, но не запускал Kotlin/ANTLR.

LLVM даёт отдельные механизмы source metadata, lexical scopes и variable records. Stable O0 slots — разумное начальное решение, но они не заменяют DeclarationId, source visibility и backend location ranges. Текущие web signatures `#dbg_assign` расходятся, поэтому parser/API compatibility должен проверяться на принятой версии. [Debug model](https://llvm.org/docs/SourceLevelDebugging.html), [assignment tracking](https://llvm.org/docs/AssignmentTracking.html).

Локальный [Clang22 ARM control](../experiments/gdb/clang-arm-result.json) показал, что порядок `-gdwarf-4` и `-gline-tables-only` меняет emissionKind и descriptors. Это не основание запрещать LineTablesOnly для P0: Clang допускает file/line/function traces без locals. Правильное решение — output capability assertions. [Clang manual](https://clang.llvm.org/docs/UsersManual.html#controlling-debug-information).

## Новый semantic blocker

[Снимок языка](../inputs/gdb/second-steps/docs/language_spec.md) не определяет однозначно, к какому x относится initializer в повторном `let x: i32 = x + 1;`. R-DEBUG-1 первоначально выдавал после-initializer binding за установленную норму. Это следует заменить G0 prerequisite: debug emitter отражает actual semantic binding, а не определяет её. Базовый shadowing fixture должен иметь разные constant initializers; различающий initializer test появляется после утверждения семантики.

DWARF start_scope и synthetic lexical blocks — возможные encodings более узкой области, но они не принимают языковое решение. [DWARF4](https://dwarfstd.org/doc/DWARF4.pdf). Аналогично DW_LANG_C99 — кандидат совместимости для скаляров, а не доказательство C semantics или полноценного parser «луча». [GDB language fallback](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Unsupported-Languages.html).

Даже «простое имя» нуждается в compatibility check: «луч» допускает identifiers `auto` и `long`, тогда как C parser GDB может трактовать их как ключевые слова. Добавлен proposed fixture для local/global/function, проверяемой quoting или symbol API формы и явной диагностики при отсутствии поддержки. Без такого теста нельзя обещать все допустимые имена без quoting.

## Постусловия вместо косвенных признаков

G0 должен показать ARM capability GDB, принятие minimal debug IR и фактический emission mode. Локальный gdb17.2 имеет x86 target и выдаёт ошибку выбора ARM даже с общим exit0; такой результат не считается успешной проверкой. P1 должен проверять declaration/frame/type/value на обязательных checkpoints, а не просто наличие DIE или совпавшее значение одноимённого global. [GDB symbols](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Symbols.html).

Подробные решения: [координаты и LLVM](../gdb-integration/01-source-and-llvm.md), [переменные и scopes](../gdb-integration/02-variables-and-scopes.md).

## Committed position

Выбираю version-pinned LLVM emitter со stable O0 slots и независимыми проверками source binding, metadata и actual debugger capabilities. Отвергаю автоматический PASS по флагу full, общему exit0, наличию секций или выбранному C99 tag. Уверенность высокая для архитектурного разделения и средняя для конкретного scalar compatibility profile. Позицию следует пересмотреть, если реальный compiler использует иной backend, утверждённая семантика initializer отличается от рассматриваемых вариантов, ARM GDB неверно разрешает выбранные scope ranges или backend не сохраняет обязательные values. До compiler/toolchain/target испытаний эти условия остаются открытыми, а P0/P1 не принимаются.
