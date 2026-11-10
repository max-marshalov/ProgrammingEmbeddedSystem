---
title: "EHABI32: CANTUNWIND и personality dependencies"
id: "hpr-arm-04"
tags: ["luch-gdb-integration-b64a7f", "gdb-research"]
created: "2026-10-29T00:00:00Z"
source: "https://github.com/ARM-software/abi-aa/blob/main/ehabi32/ehabi32.rst"
source_domain: "github.com"
tier: "ground_truth"
content_type: "docs"
type: "raw"
status: "review"
fetch_provider: "web-tool"
utility_score: 14
---

# EHABI32: CANTUNWIND и personality dependencies

EXIDX_CANTUNWIND имеет специальное значение 0x1 и сообщает runtime, что соответствующий кадр не раскручивается. EHABI отдельно определяет personality routines; object producer обязан обозначать зависимость от нужной routine релокацией R_ARM_NONE. Поэтому наличие .ARM.exidx само по себе не доказывает поддержку bt, а включение runtime unwind может вызвать новые linker dependencies. Host DWARF и EHABI должны оцениваться раздельно.

Поддержка: «associated frames cannot be unwound».

Граница: EHABI runtime contract; not a claim that GDB cannot use other unwind strategies.

R-DEBUG-1: разделы 9, 13; D07, D12, D18.
