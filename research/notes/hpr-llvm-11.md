---
title: "DWARF Version 4 — object scopes and location lists"
id: hpr-llvm-11
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://dwarfstd.org/doc/DWARF4.pdf
source_domain: dwarfstd.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
read_status: relevant-sections-read
---

# DWARF Version 4 — object scopes and location lists

DWARF4 различает видимость объекта и location. Location lists описывают меняющееся хранение; start_scope может сузить область объекта внутри охватывающего блока. Это даёт стандартное основание для проверки раннего initializer и shadowing, но само по себе не доказывает поддержку нужного frontend encoding в GDB. Relevant reading: §§2.6, 4.1, печатные страницы 26–32 и 68–72.

Короткая опорная цитата: «The scope of a variable may begin somewhere».

Связь: R-DEBUG-1 §§5, 8; D11, D14, D15.

Метод: relevant sections открыты через web tool; карточка не является полной копией страницы. Доступ проверен 2026-10-29.
