---
title: "LLVM DIBuilder class API"
id: hpr-llvm-13
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://llvm.org/doxygen/classllvm_1_1DIBuilder.html
source_domain: llvm.org
tier: ground_truth
content_type: code
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
read_status: relevant-sections-read
---

# LLVM DIBuilder class API

DIBuilder предоставляет создание lexical blocks, исходных типов, функций и variable descriptors, а finalize достраивает отложенные descriptors. Это удобный интерфейс для существующего native LLVM integration, не основание навязывать Kotlin-проекту JNI. Doxygen показывает LLVM 24.0.0git; команды и сигнатуры должны проверяться по реально принятой версии. Scope descriptor без машинных диапазонов недостаточен для проверки shadowing.

Короткая опорная цитата: «Construct any deferred debug info descriptors.».

Связь: R-DEBUG-1 §§4, 8; D11, D14.

Метод: relevant sections открыты через web tool; карточка не является полной копией страницы. Доступ проверен 2026-10-29.
