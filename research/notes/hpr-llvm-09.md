---
title: "LLVM Instruction Referencing for debug info"
id: hpr-llvm-09
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://llvm.org/docs/InstrRefDebugInfo.html
source_domain: llvm.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
read_status: relevant-sections-read
---

# LLVM Instruction Referencing for debug info

Instruction referencing разделяет идентичность вычисленного значения и номер регистра, который может измениться при allocation. Backend связывает debug information с определяющим machine operand и отслеживает замены. Потерянное значение должно стать недоступным, а не stale. Приведённые machine examples иллюстрируют механизм; документ не устанавливает одинаковую включённость этого пути для всех ARM targets и версий.

Короткая опорная цитата: «the variable location is safely dropped».

Связь: R-DEBUG-1 §§8; D11, D12, D15.

Метод: relevant sections открыты через web tool; карточка не является полной копией страницы. Доступ проверен 2026-10-29.
