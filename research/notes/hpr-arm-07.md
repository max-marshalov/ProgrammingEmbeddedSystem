---
title: "GNU as CFI: выбор .debug_frame или .eh_frame"
id: "hpr-arm-07"
tags: ["luch-gdb-integration-b64a7f", "gdb-research"]
created: "2026-10-29T00:00:00Z"
source: "https://sourceware.org/binutils/docs/as/CFI-directives.html"
source_domain: "sourceware.org"
tier: "ground_truth"
content_type: "docs"
type: "raw"
status: "review"
fetch_provider: "web-tool"
utility_score: 14
---

# GNU as CFI: выбор .debug_frame или .eh_frame

Ассемблерная директива .cfi_sections выбирает .eh_frame, .debug_frame либо обе секции; по умолчанию используется .eh_frame. Правила CFA и сохранённых регистров задаются другими CFI-директивами. Это полезный независимый контракт формата для анализа backend output и ручного runtime assembly. Он не означает, что передача произвольного флага llc автоматически изменит выбранную LLVM ARM unwind strategy.

Поддержка: «The default if this directive is not used is .cfi_sections .eh_frame.».

Граница: GNU assembler interface, not an LLVM IR API or tested project command.

R-DEBUG-1: разделы 9, 13; D07, D12, D18.
