---
title: "LLVM ARMAsmPrinter: Thumb function marking"
id: "hpr-arm-18"
tags: ["luch-gdb-integration-b64a7f", "gdb-research"]
created: "2026-10-29T00:00:00Z"
source: "https://raw.githubusercontent.com/llvm/llvm-project/main/llvm/lib/Target/ARM/ARMAsmPrinter.cpp"
source_domain: "raw.githubusercontent.com"
tier: "ground_truth"
content_type: "code"
type: "raw"
status: "review"
fetch_provider: "web-tool"
utility_score: 14
---

# LLVM ARMAsmPrinter: Thumb function marking

ARMAsmPrinter при входе в функцию различает Thumb и Arm state, вызывает emitCode16/emitThumbFunc для Thumb function и затем общий emitter label. Это показывает, что важная target marking уже находится в штатном backend. Frontend должен сохранять linkage и правильный target, а не вручную корректировать все function addresses или подменять machine state ради debugger.

Поддержка: «TS.emitThumbFunc(CurrentFnSym);».

Граница: Main source, not verified LLVM23.1 local output.

R-DEBUG-1: разделы 4, 9; D01, D17.
