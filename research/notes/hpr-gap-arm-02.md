---
title: "AAPCS32 2025Q4: stack и register preservation"
id: "hpr-gap-arm-02"
tags: ["luch-gdb-integration-b64a7f", "gdb-research", "gap-fetch"]
created: "2026-10-29T00:00:00Z"
source: "https://raw.githubusercontent.com/ARM-software/abi-aa/2025Q4/aapcs32/aapcs32.rst"
source_domain: "raw.githubusercontent.com"
tier: "ground_truth"
content_type: "docs"
type: "raw"
status: "review"
fetch_provider: "web-tool"
utility_score: 18
---

# AAPCS32 2025Q4: stack и register preservation

Редакция2025Q4 датирована23 января2026 и имеет статус Release. Проверены word alignment стека в общем случае, double-word alignment на публичной границе, сохраняемые registers и зависимая от платформы роль r9. Документ отдельно допускает разные уровни frame-chain policy. Он подтверждает требования к выбранному PCS; наличие frame pointer не является универсальной заменой фактического unwinding-контракта.

Связь: CG-05; R-DEBUG-1 §§3,9; D07,D12.
