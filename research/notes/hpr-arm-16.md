---
title: "GNU ld: NOLOAD не равно non-allocatable"
id: "hpr-arm-16"
tags: ["luch-gdb-integration-b64a7f", "gdb-research"]
created: "2026-10-29T00:00:00Z"
source: "https://sourceware.org/binutils/docs/ld/Output-Section-Type.html"
source_domain: "sourceware.org"
tier: "ground_truth"
content_type: "docs"
type: "raw"
status: "review"
fetch_provider: "web-tool"
utility_score: 14
---

# GNU ld: NOLOAD не равно non-allocatable

GNU ld описывает NOLOAD как секцию без загрузки, но отдельно предупреждает об ELF behavior: память для неё может резервироваться при исполнении. COPY/INFO/OVERLAY имеют иной смысл и снимают allocation. Для debug metadata требуется проверять отсутствие SHF_ALLOC/PT_LOAD; одно NOLOAD не является полным решением. Для heap/stack reservation NOLOAD подходит иной цели — не добавлять initializer bytes в образ.

Поддержка: «The section should be marked as not loadable».

Граница: Manual flags ELF-specific behavior as a possible future change; pin toolchain.

R-DEBUG-1: разделы 7, 13; D18.
