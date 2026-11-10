---
title: "Историческое LLVM-обсуждение: unwind flags требуют version check"
id: "hpr-arm-20"
tags: ["luch-gdb-integration-b64a7f", "gdb-research"]
created: "2026-10-29T00:00:00Z"
source: "https://lists.llvm.org/pipermail/llvm-dev/2014-February/070119.html"
source_domain: "lists.llvm.org"
tier: "ground_truth"
content_type: "docs"
type: "raw"
status: "review"
fetch_provider: "web-tool"
utility_score: 14
---

# Историческое LLVM-обсуждение: unwind flags требуют version check

В обсуждении maintainers 2014 года разделяются exception constructs, unwind-table emission и DWARF frame generation; старые ARM flags и поведение были предметом рефакторинга. Этот источник полезен как контрпример копированию советов без версии. Он не подтверждает актуальную комбинацию флагов LLVM23.1. Решение следует опирать на текущую документацию, соответствующий source tag и эксперимент с final ELF.

Поддержка: «The main difference I see between -fexceptions and -funwind-tables is:».

Граница: Historical 2014 discussion; deliberately not normative for current LLVM.

R-DEBUG-1: разделы 3, 9; D07, D18.
