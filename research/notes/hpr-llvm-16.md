---
title: "LLVM C API — Debug Information"
id: hpr-llvm-16
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://llvm.org/doxygen/group__LLVMCCoreDebugInfo.html
source_domain: llvm.org
tier: ground_truth
content_type: code
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
read_status: relevant-sections-read
---

# LLVM C API — Debug Information

C API содержит операции для metadata и вставки Declare/DbgValue records перед инструкцией или в конец блока. Предусловие нового формата явно указано. Это даёт вариант уже существующим Kotlin bindings поверх C API; при text IR emitter зависимость не нужна. Doxygen относится к 24.0.0git, поэтому имена и availability проверяются в принятом binding, не только в web reference.

Короткая опорная цитата: «Only use in "new debug format"».

Связь: R-DEBUG-1 §§4, 8; D11, D15.

Метод: relevant sections открыты через web tool; карточка не является полной копией страницы. Доступ проверен 2026-10-29.
