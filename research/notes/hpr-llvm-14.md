---
title: "LLVM DebugInfoMetadata.h — emission-kind model"
id: hpr-llvm-14
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://llvm.org/doxygen/DebugInfoMetadata_8h_source.html
source_domain: llvm.org
tier: ground_truth
content_type: code
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
read_status: relevant-sections-read
---

# LLVM DebugInfoMetadata.h — emission-kind model

Исходный header показывает отдельные значения NoDebug, FullDebug, LineTablesOnly и DebugDirectivesOnly и хранимый emission kind compile unit. Наличие enum не задаёт приёмку отладчика: итог зависит также от emitter и последующей генерации. Это полезный upstream source для проверки binding и serialization, но открытая версия помечена LLVM 24.0.0git, а не выбранным проектом релизом.

Дословная цитата не использована; карточка содержит аналитический пересказ прочитанных разделов.

Связь: R-DEBUG-1 §§7, 8; D02, D11, D19.

Метод: relevant sections открыты через web tool; карточка не является полной копией страницы. Доступ проверен 2026-10-29.
