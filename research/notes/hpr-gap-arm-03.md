---
title: "EHABI32 2025Q4: purpose и runtime dependencies"
id: "hpr-gap-arm-03"
tags: ["luch-gdb-integration-b64a7f", "gdb-research", "gap-fetch"]
created: "2026-10-29T00:00:00Z"
source: "https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/ehabi32/ehabi32.rst"
source_domain: "raw.githubusercontent.com"
tier: "ground_truth"
content_type: "docs"
type: "raw"
status: "review"
fetch_provider: "web-tool"
utility_score: 18
---

# EHABI32 2025Q4: purpose и runtime dependencies

Редакция2025Q4 от23 января2026 сохраняет CANTUNWIND=0x1, dependency-relocation к personality и разделение relocatable/executable representation. Она рассматривает runtime exception propagation, с ограничениями для leaf functions и prologue/epilogue. Эти правила не доказывают достаточность .ARM.exidx для любого debugger stop. Отсутствие runtime unwind и наличие host CFI остаются разными решениями, что важно для freestanding runtime без дополнительных библиотек.

Связь: CG-05; R-DEBUG-1 §§9,13; D07,D12,D18.
