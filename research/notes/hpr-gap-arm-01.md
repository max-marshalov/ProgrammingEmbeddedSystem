---
title: "AADWARF32 2025Q4: датированный контракт debugger CFI"
id: "hpr-gap-arm-01"
tags: ["luch-gdb-integration-b64a7f", "gdb-research", "gap-fetch"]
created: "2026-10-29T00:00:00Z"
source: "https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/aadwarf32/aadwarf32.rst"
source_domain: "raw.githubusercontent.com"
tier: "ground_truth"
content_type: "docs"
type: "raw"
status: "review"
fetch_provider: "web-tool"
utility_score: 18
---

# AADWARF32 2025Q4: датированный контракт debugger CFI

Закреплённая редакция имеет release2025Q4, issue date23 января2026 и статус Release. В разделе обязанностей producers of relocatable files подтверждается требование .debug_frame для debugger unwinding. CFA определяется относительно call-site SP предыдущего кадра; заданы CIE defaults и регистровая нумерация. Это документальная опора выбранного Arm32 ABI-профиля, а не доказательство реализации любого ARM backend или успешного bt в «луче».

Связь: CG-05; R-DEBUG-1 §§9,13; D07,D12,D15.
