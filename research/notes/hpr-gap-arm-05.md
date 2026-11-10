---
title: "LLVM23.1 DebugInfo C API: Declare и DbgValue records"
id: "hpr-gap-arm-05"
tags: ["luch-gdb-integration-b64a7f", "gdb-research", "gap-fetch"]
created: "2026-10-29T00:00:00Z"
source: "https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/include/llvm-c/DebugInfo.h"
source_domain: "raw.githubusercontent.com"
tier: "ground_truth"
content_type: "code"
type: "raw"
status: "review"
fetch_provider: "stdlib-http"
utility_score: 18
---

# LLVM23.1 DebugInfo C API: Declare и DbgValue records

Заголовок точного тега23.1.0 содержит InsertDeclareRecordBefore/AtEnd и InsertDbgValueRecordBefore/AtEnd, CreateAutoVariable и CreateParameterVariable. Вставка records требует new debug format; вариант AtEnd размещается до terminator при его наличии. Это подтверждает минимальную API-поверхность для уже существующего binding, но не её экспонирование выбранной Kotlin-библиотекой и не корректность ABI вызовов. Устанавливать новый JNI/API слой на основании этого файла не требуется.

Связь: CG-01; R-DEBUG-1 §§4,8; D11,D15,D19.

Raw source: `research/runs/luch-gdb-integration-b64a7f/temp/llvm23-debug-c-api.source.txt`; SHA-256 `27f662ca1d6d297175023b84eaf1680f58efb66cb9f42b96a17c5edf65f0055d`; HTTP200.
