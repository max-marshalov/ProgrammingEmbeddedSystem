---
title: "LLVM Debugify.cpp — synthetic and original preservation modes"
id: hpr-llvm-17
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://llvm.org/doxygen/Debugify_8cpp_source.html
source_domain: llvm.org
tier: ground_truth
content_type: code
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
read_status: relevant-sections-read
---

# LLVM Debugify.cpp — synthetic and original preservation modes

Upstream implementation различает synthetic и original режимы debugify: первый создаёт искусственную metadata для проверки сохранности, второй проверяет исходную информацию. Это позволяет локализовать дефект transformation отдельно от frontend mapping. Не следует смешивать метрику сохранности с правильностью имён, shadowing, runtime stops или значений. Источник относится к current 24.0.0git и требует проверки доступности нужных passes.

Короткая опорная цитата: «The `synthetic` mode is default one.».

Связь: R-DEBUG-1 §§5, 13; D10, D15, D19.

Метод: relevant sections открыты через web tool; карточка не является полной копией страницы. Доступ проверен 2026-10-29.
