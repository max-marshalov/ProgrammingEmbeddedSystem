---
title: "LLVM IR verifier — debug-record and argument checks"
id: hpr-llvm-15
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://llvm.org/doxygen/Verifier_8cpp_source.html
source_domain: llvm.org
tier: ground_truth
content_type: code
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
read_status: relevant-sections-read
---

# LLVM IR verifier — debug-record and argument checks

Verifier отдельно проверяет debug records, их markers, допустимые locations, fragments, compilation units и конфликтующие descriptors аргументов. Debug-info ошибки выделены относительно обычных IR ошибок. Frontend должен учитывать этот результат, чтобы предупреждение с последующим удалением metadata не выглядело успешной full-сборкой. Это структурная защита и источник negative fixtures, но не oracle семантических значений target.

Короткая опорная цитата: «conflicting debug info for argument».

Связь: R-DEBUG-1 §§5, 8, 13; D11, D15, D19.

Метод: relevant sections открыты через web tool; карточка не является полной копией страницы. Доступ проверен 2026-10-29.
