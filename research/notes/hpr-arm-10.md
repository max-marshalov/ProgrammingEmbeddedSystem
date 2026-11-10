---
title: "LLVM ARMException: debug CFI и EHABI управляются раздельно"
id: "hpr-arm-10"
tags: ["luch-gdb-integration-b64a7f", "gdb-research"]
created: "2026-10-29T00:00:00Z"
source: "https://raw.githubusercontent.com/llvm/llvm-project/main/llvm/lib/CodeGen/AsmPrinter/ARMException.cpp"
source_domain: "raw.githubusercontent.com"
tier: "ground_truth"
content_type: "code"
type: "raw"
status: "review"
fetch_provider: "web-tool"
utility_score: 14
---

# LLVM ARMException: debug CFI и EHABI управляются раздельно

ARMException отдельно проверяет CFISection::Debug и выпускает CFI start/end, а EHABI path решает, нужны ли unwind table entry и personality. При отсутствии соответствующих требований вызывается emitCantUnwind. Это прямое опровержение предположения, будто наличие .fnstart/.ARM.exidx гарантирует debugger unwind. Код показывает возможный механизм host debug frame, но параметры конкретного compiler и итоговый ELF ещё требуется проверить.

Поддержка: «ATS.emitCantUnwind();».

Граница: Main source; do not copy old undocumented flags or claim local test.

R-DEBUG-1: разделы 4, 9; D07, D12, D18.
