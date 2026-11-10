---
title: "GDB symbol and scope inspection"
id: hpr-root-10
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://sourceware.org/gdb/current/onlinedocs/gdb.html/Symbols.html
source_domain: sourceware.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# GDB symbol and scope inspection

GDB can inspect variable types, symbol locations and lexical scopes; file-qualified names may require quoting. Test these facilities alongside values so a same-named global cannot accidentally satisfy an assertion about a local.

Supporting excerpt: List all the variables local to the lexical scope

Read: 2026-10-29; current documentation, not proof of the locally installed version.

Coverage: Q4; R-DEBUG-1 sections 8, 13; D11, D14. Source was actually opened; no target execution claimed.
