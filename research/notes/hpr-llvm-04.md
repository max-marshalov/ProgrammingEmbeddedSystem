---
title: "LLVM Debug Info Assignment Tracking"
id: hpr-llvm-04
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://llvm.org/docs/AssignmentTracking.html
source_domain: llvm.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
read_status: relevant-sections-read
---

# LLVM Debug Info Assignment Tracking

Assignment tracking связывает исходное присваивание с выполняющим store через DIAssignID, позволяя позже выбирать memory или non-memory location. Это развитие обычных declare/value records, а не обязательная часть минимальной O0-интеграции. opt запускает преобразование только по запросу. Страница содержит незавершённые случаи и версионные особенности, поэтому её пример сигнатуры требует проверки перед переносом.

Короткая опорная цитата: «`opt` will not run the pass unless asked».

Связь: R-DEBUG-1 §§8; D11, D15, D19.

Метод: relevant sections открыты через web tool; карточка не является полной копией страницы. Доступ проверен 2026-10-29.
