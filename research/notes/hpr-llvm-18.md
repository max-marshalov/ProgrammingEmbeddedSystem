---
title: "DWARF Language Codes — registration and C99 value"
id: hpr-llvm-18
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://dwarfstd.org/languages.html
source_domain: dwarfstd.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
read_status: relevant-sections-read
---

# DWARF Language Codes — registration and C99 value

Официальный реестр перечисляет DW_AT_language, включая C99, и объясняет процедуру добавления языкового кода между версиями стандарта. Для «луча» нельзя придумывать занятый или неизвестный numeric value и ожидать поддержки debugger. Выбор C-совместимого scalar profile остаётся проверяемым компромиссом; регистрация честного языка и наличие его expression parser в GDB являются разными задачами.

Короткая опорная цитата: «new language codes may be added».

Связь: R-DEBUG-1 §§8; D11, D19.

Метод: relevant sections открыты через web tool; карточка не является полной копией страницы. Доступ проверен 2026-10-29.
