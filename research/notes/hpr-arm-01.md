---
title: "AAPCS32: стек и сохраняемые регистры"
id: "hpr-arm-01"
tags: ["luch-gdb-integration-b64a7f", "gdb-research"]
created: "2026-10-29T00:00:00Z"
source: "https://github.com/ARM-software/abi-aa/blob/main/aapcs32/aapcs32.rst"
source_domain: "github.com"
tier: "ground_truth"
content_type: "docs"
type: "raw"
status: "review"
fetch_provider: "web-tool"
utility_score: 14
---

# AAPCS32: стек и сохраняемые регистры

AAPCS32 задаёт выравнивание стека и сохранение регистров, необходимые для правильного caller context. На публичной границе стек выровнен на восемь байт; набор callee-saved включает r4–r8, r10, r11 и SP, а роль r9 зависит от варианта PCS. Это нормативный ABI-контракт, а не свидетельство соблюдения его будущим компилятором. G0 должен сопоставить выбранные target и runtime с этой схемой.

Поддержка: «SP mod 8 = 0.».

Граница: ABI main branch; platform PCS variant must be selected.

R-DEBUG-1: разделы 3, 9; D07, D12.
