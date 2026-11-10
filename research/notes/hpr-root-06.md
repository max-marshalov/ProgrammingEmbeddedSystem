---
title: "GDB source search and substitution"
id: hpr-root-06
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://sourceware.org/gdb/current/onlinedocs/gdb.html/Source-Path.html
source_domain: sourceware.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# GDB source search and substitution

GDB searches recorded paths and configured source directories; substitution rewrites recorded directory prefixes. This locates sources but does not attest that their contents match compilation. Preserve full logical paths and test moved trees.

Supporting excerpt: GDB has a list of directories to search for source files

Read: 2026-10-29; current documentation, not proof of the locally installed version.

Coverage: Q2; R-DEBUG-1 sections 6; D10. Source was actually opened; no target execution claimed.
