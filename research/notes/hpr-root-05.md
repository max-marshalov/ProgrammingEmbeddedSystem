---
title: "Kotlin immutable strings and newline transformations"
id: hpr-root-05
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://kotlinlang.org/docs/strings.html
source_domain: kotlinlang.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# Kotlin immutable strings and newline transformations

String contents are immutable, while trimIndent/trimMargin create a transformed string and normalize its newline separators. Compiler source loading must avoid applying such transformations after source offsets have been calculated.

Supporting excerpt: the resulting string uses only newline

Read: 2026-10-29; current documentation, not proof of the locally installed version.

Coverage: Q2; R-DEBUG-1 sections 5; D10. Source was actually opened; no target execution claimed.
