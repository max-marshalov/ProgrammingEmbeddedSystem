---
title: "GDB automatic language inference"
id: hpr-root-11
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://sourceware.org/gdb/current/onlinedocs/gdb.html/Automatically.html
source_domain: sourceware.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# GDB automatic language inference

Automatic mode normally selects the language recorded for the current frame, while unknown file/frame situations can retain a previous language with a warning. Tests must inspect the actual selected language instead of inferring it from the .luch suffix.

Supporting excerpt: GDB sets the working language to the language recorded for the function in that frame.

Read: 2026-10-29; current documentation, not proof of the locally installed version.

Coverage: Q4; R-DEBUG-1 sections 8; D11. Source was actually opened; no target execution claimed.
