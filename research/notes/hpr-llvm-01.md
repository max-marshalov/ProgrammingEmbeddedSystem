---
title: "Source Level Debugging with LLVM"
id: hpr-llvm-01
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://llvm.org/docs/SourceLevelDebugging.html
source_domain: llvm.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
read_status: relevant-sections-read
---

# Source Level Debugging with LLVM

LLVM связывает исходные объекты и IR через metadata и debug records. Declare описывает адрес, value — значение; одинаковое имя не заменяет отдельную идентичность переменной. Отслеживание продолжается через instruction selection, register allocation и layout. Для O0 полезны стабильные slots, но достоверность значений проверяется на PC. Это документация current, а не подтверждение конкретной сборки.

Короткая опорная цитата: «these two models must never be mixed».

Связь: R-DEBUG-1 §§4, 8; D04, D11, D15.

Метод: relevant sections открыты через web tool; карточка не является полной копией страницы. Доступ проверен 2026-10-29.
