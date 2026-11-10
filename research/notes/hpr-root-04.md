---
title: "Kotlin characters and Unicode"
id: hpr-root-04
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://kotlinlang.org/docs/characters.html
source_domain: kotlinlang.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# Kotlin characters and Unicode

Kotlin Char is a UTF-16 code unit; a supplementary Unicode character occupies two Char values. A code-point offset can therefore differ from Kotlin String indexing and encoded UTF-8 byte offsets.

Supporting excerpt: The `Char` type represents a single character as a UTF-16 code unit.

Read: 2026-10-29; current documentation, not proof of the locally installed version.

Coverage: Q2; R-DEBUG-1 sections 5; D10. Source was actually opened; no target execution claimed.
