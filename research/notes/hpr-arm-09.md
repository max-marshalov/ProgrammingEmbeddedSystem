---
title: "LLVM ARMFrameLowering: CFI следует фактическому прологу"
id: "hpr-arm-09"
tags: ["luch-gdb-integration-b64a7f", "gdb-research"]
created: "2026-10-29T00:00:00Z"
source: "https://raw.githubusercontent.com/llvm/llvm-project/main/llvm/lib/Target/ARM/ARMFrameLowering.cpp"
source_domain: "raw.githubusercontent.com"
tier: "ground_truth"
content_type: "code"
type: "raw"
status: "review"
fetch_provider: "web-tool"
utility_score: 14
---

# LLVM ARMFrameLowering: CFI следует фактическому прологу

Текущий ARM backend вставляет DWARF CFI после определения фактических prologue instructions: описывает сохранённые регистры и изменение CFA, включая переход на frame pointer. Источник также показывает, что выбор FP зависит от архитектуры и ОС. Это подтверждает границу ответственности: frontend сообщает semantic metadata, backend строит реальные frame rules. Копировать предполагаемые offsets из Kotlin emitter нельзя.

Поддержка: «recording where each register ended up».

Граница: Read main source; LLVM23.1-tagged raw URL failed, so exact pinned behavior remains open.

R-DEBUG-1: разделы 4, 9; D07, D12, D15.
