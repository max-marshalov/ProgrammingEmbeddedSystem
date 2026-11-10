---
title: "ANTLR CharStreams constructors"
id: hpr-root-03
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://www.antlr.org/api/Java/org/antlr/v4/runtime/CharStreams.html
source_domain: www.antlr.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# ANTLR CharStreams constructors

The modern stream constructors support non-BMP Unicode and explicit decoding error handling. Select one decoding/stream policy and retain immutable original bytes; do not mix legacy and code-point index conventions.

Supporting excerpt: The motivation was to support Unicode code points > U+FFFF.

Read: 2026-10-29; current documentation (ANTLR API 4.13.2 where stated), not proof of the locally installed version.

Coverage: Q2; R-DEBUG-1 sections 5; D10. Source was actually opened; no target execution claimed.
