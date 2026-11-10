---
title: "LLVM23.1 SourceLevelDebugging: минимальный textual record contract"
id: "hpr-gap-arm-06"
tags: ["luch-gdb-integration-b64a7f", "gdb-research", "gap-fetch"]
created: "2026-10-29T00:00:00Z"
source: "https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/docs/SourceLevelDebugging.md"
source_domain: "raw.githubusercontent.com"
tier: "ground_truth"
content_type: "docs"
type: "raw"
status: "review"
fetch_provider: "stdlib-http"
utility_score: 18
---

# LLVM23.1 SourceLevelDebugging: минимальный textual record contract

Точная документация23.1.0 имеет расширение.md: старый.rst URL возвращает404. Подтверждены четырёхоперандные declare/value records с DILocalVariable, DIExpression и DILocation, различие address/value и запрет смешивать records с legacy intrinsics внутри module. Минимальный declare/value путь обоснован без обязательного assignment tracking. Parser acceptance и verifier на фактическом LLVM23 executable должны быть проверены отдельно, как и дальнейшие final-link/target шаги.

Связь: CG-01; R-DEBUG-1 §§4,8,13; D11,D15,D19.

Raw source: `research/runs/luch-gdb-integration-b64a7f/temp/llvm23-debug-doc.source.txt`; SHA-256 `fb70db5ecf8090683718d97a6c74a71d2af594d3d822c46e0b656330760f4714`; HTTP200.
