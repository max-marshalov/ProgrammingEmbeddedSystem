---
title: "GDB working language selection"
id: hpr-root-09
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://sourceware.org/gdb/current/onlinedocs/gdb.html/Manually.html
source_domain: sourceware.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# GDB working language selection

Selecting a working language manually prevents automatic per-frame selection. The same expression text can have different meaning in different languages; setting C is a compatibility decision with documented limits, not a semantic translation.

Supporting excerpt: Setting the language manually prevents GDB from updating the working language automatically.

Read: 2026-10-29; current documentation, not proof of the locally installed version.

Coverage: Q4; R-DEBUG-1 sections 8; D11. Source was actually opened; no target execution claimed.
