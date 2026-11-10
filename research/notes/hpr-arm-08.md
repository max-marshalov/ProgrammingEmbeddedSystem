---
title: "GNU readelf: frames, decodedline и ARM unwind"
id: "hpr-arm-08"
tags: ["luch-gdb-integration-b64a7f", "gdb-research"]
created: "2026-10-29T00:00:00Z"
source: "https://sourceware.org/binutils/docs/binutils/readelf.html"
source_domain: "sourceware.org"
tier: "ground_truth"
content_type: "docs"
type: "raw"
status: "review"
fetch_provider: "web-tool"
utility_score: 14
---

# GNU readelf: frames, decodedline и ARM unwind

readelf раздельно показывает заголовки, сегменты, секции, символы, архитектурные атрибуты, unwind и DWARF frame/line/info данные. Статический acceptance должен анализировать именно эти данные и адреса финального ELF. Успешный exit status не доказывает правильный bt или source stepping; дизассемблирование и реальное выполнение дополняют статическую проверку. Точные названия опций сверяются с установленной версией binutils.

Поддержка: «--debug-dump=frames».

Граница: Current binutils manual; command presence is not execution correctness.

R-DEBUG-1: разделы 7, 9, 13; D07, D10, D18.
