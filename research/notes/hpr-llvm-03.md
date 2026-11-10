---
title: "LLVM migration from intrinsics to debug records"
id: hpr-llvm-03
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://llvm.org/docs/RemoveDIsDebugInfo.html
source_domain: llvm.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
read_status: relevant-sections-read
---

# LLVM migration from intrinsics to debug records

Документ описывает переход с debug intrinsics на неинструкционные records, API builder insertion и textual IR. Изменение формы затрагивает обходы basic blocks и места вставки. Для Kotlin binding или текстового emitter нужно выбрать поддерживаемую форму и учитывать порядок records относительно инструкции. Это руководство migration, поэтому название функции из примера нельзя считать стабильным ABI.

Дословная цитата не использована; карточка содержит аналитический пересказ прочитанных разделов.

Связь: R-DEBUG-1 §§4, 8; D11, D15, D19.

Метод: relevant sections открыты через web tool; карточка не является полной копией страницы. Доступ проверен 2026-10-29.
