---
title: "LLVM23.1 ARMException: точный source tag для Debug CFI"
id: "hpr-gap-arm-04"
tags: ["luch-gdb-integration-b64a7f", "gdb-research", "gap-fetch"]
created: "2026-10-29T00:00:00Z"
source: "https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/lib/CodeGen/AsmPrinter/ARMException.cpp"
source_domain: "raw.githubusercontent.com"
tier: "ground_truth"
content_type: "code"
type: "raw"
status: "review"
fetch_provider: "stdlib-http"
utility_score: 18
---

# LLVM23.1 ARMException: точный source tag для Debug CFI

Точный llvmorg-23.1.0 файл прочитан через HTTPS после отказа web-cache. beginFunction выбирает CFISection::Debug и задаёт debug CFI output; markFunctionEnd завершает его. endFunction отдельно принимает решение о CantUnwind/personality. Таким образом ключевое разделение подтверждено именно в целевой линии, а не только в main. Файл не устанавливает команды frontend или наличие всех условий этого path в конкретной сборке.

Связь: CG-01; R-DEBUG-1 §§4,9; D07,D12,D18.

Raw source: `research/runs/luch-gdb-integration-b64a7f/temp/llvm23-arm-exception.source.txt`; SHA-256 `bd25e9809e2e4fe7652cf77020b4d920c076b6a8839721b8e59cb2e3c930ccf3`; HTTP200.
