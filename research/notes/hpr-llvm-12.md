---
title: "DWARF Version 5 — base types and language attributes"
id: hpr-llvm-12
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://dwarfstd.org/doc/DWARF5.pdf
source_domain: dwarfstd.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
read_status: relevant-sections-read
---

# DWARF Version 5 — base types and language attributes

DWARF5 задаёт базовые типы через размер storage и encoding, включая signed, unsigned и boolean; отдельные битовые атрибуты уточняют нестандартное размещение. Compilation unit содержит language attribute. Эти представления подходят для scalar подмножества, но не добавляют синтаксический анализ нового языка в debugger. Relevant reading: §5.1 и CU attributes; первоначальный профиль спецификации остаётся DWARF4.

Короткая опорная цитата: «A base type entry has a DW_AT_encoding attribute».

Связь: R-DEBUG-1 §§7, 8; D11, D15.

Метод: relevant sections открыты через web tool; карточка не является полной копией страницы. Доступ проверен 2026-10-29.
