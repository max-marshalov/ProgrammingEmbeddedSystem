---
title: "AADWARF32: host unwind и Canonical Frame Address"
id: "hpr-arm-02"
tags: ["luch-gdb-integration-b64a7f", "gdb-research"]
created: "2026-10-29T00:00:00Z"
source: "https://github.com/ARM-software/abi-aa/blob/main/aadwarf32/aadwarf32.rst"
source_domain: "github.com"
tier: "ground_truth"
content_type: "docs"
type: "raw"
status: "review"
fetch_provider: "web-tool"
utility_score: 14
---

# AADWARF32: host unwind и Canonical Frame Address

Arm DWARF ABI прямо требует генерацию .debug_frame для поддержки раскрутки отладчиком, включая случаи без других debug tables и с оптимизацией. CFA определяется как значение SP в точке вызова предыдущего кадра. Следовательно, выбор .debug_frame в R-DEBUG-1 имеет нормативную опору; наличие line table или frame pointer не заменяет CFI. Возможность конкретного LLVM backend и GDB всё равно проверяется на конечном ELF.

Поддержка: «producers must always generate .debug_frame sections».

Граница: Normative Arm ABI main branch; implementation conformance remains untested.

R-DEBUG-1: разделы 9, 13; D07, D12, D18.
