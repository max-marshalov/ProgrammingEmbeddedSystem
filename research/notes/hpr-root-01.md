---
title: "ANTLR CodePointCharStream"
id: hpr-root-01
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://www.antlr.org/api/Java/org/antlr/v4/runtime/CodePointCharStream.html
source_domain: www.antlr.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# ANTLR CodePointCharStream

Input is a series of Unicode code points rather than UTF-16 units; stream offsets therefore cannot be copied into UTF-8 byte spans. Build a mapping using the actual stream implementation.

Supporting excerpt: Unicode code points, instead of a series of UTF-16 code units.

Read: 2026-10-29; current documentation (ANTLR API 4.13.2 where stated), not proof of the locally installed version.

Coverage: Q2; R-DEBUG-1 sections 5; D10. Source was actually opened; no target execution claimed.
