---
title: "ANTLR Token API"
id: hpr-root-02
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://www.antlr.org/api/Java/org/antlr/v4/runtime/Token.html
source_domain: www.antlr.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# ANTLR Token API

Token start/stop are character-stream indices, the stop denotes the last character, and optional indices may be -1. Half-open spans need conversion and explicit handling of synthetic/EOF tokens.

Supporting excerpt: The last character index of the token.

Read: 2026-10-29; current documentation (ANTLR API 4.13.2 where stated), not proof of the locally installed version.

Coverage: Q2; R-DEBUG-1 sections 5; D10. Source was actually opened; no target execution claimed.
