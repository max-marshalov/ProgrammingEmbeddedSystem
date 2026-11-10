---
title: "GNU ld: VMA и LMA"
id: "hpr-arm-15"
tags: ["luch-gdb-integration-b64a7f", "gdb-research"]
created: "2026-10-29T00:00:00Z"
source: "https://sourceware.org/binutils/docs/ld/Output-Section-LMA.html"
source_domain: "sourceware.org"
tier: "ground_truth"
content_type: "docs"
type: "raw"
status: "review"
fetch_provider: "web-tool"
utility_score: 14
---

# GNU ld: VMA и LMA

Linker различает runtime VMA и load LMA; AT/AT> задают адрес загрузки. Типичный ROM image хранит initial data в flash, а startup копирует их в RAM. Поэтому manifest, BIN extraction и readback должны учитывать обе адресные модели и фазу запуска. Сравнение уже изменяемой RAM .data с исходными initializer bytes не подходит как универсальная проверка firmware identity.

Поддержка: «Every section has a virtual address (VMA) and a load address (LMA)».

Граница: GNU ld semantics; compare LLD deviations and actual project linker script.

R-DEBUG-1: разделы 7, 10, 13; D17, D18.
