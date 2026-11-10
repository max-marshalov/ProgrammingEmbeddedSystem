---
title: "GDB unsupported languages"
id: hpr-root-07
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://sourceware.org/gdb/current/onlinedocs/gdb.html/Unsupported-Languages.html
source_domain: sourceware.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# GDB unsupported languages

GDB offers minimal for unsupported source languages. This provides limited debugger expression facilities, not the language's own semantics. A new DWARF tag or source suffix does not create a Luch expression parser.

Supporting excerpt: a pseudo-language, called `minimal`

Read: 2026-10-29; current documentation, not proof of the locally installed version.

Coverage: Q4; R-DEBUG-1 sections 8; D11, D14. Source was actually opened; no target execution claimed.
