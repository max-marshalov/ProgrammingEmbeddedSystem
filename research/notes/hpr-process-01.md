---
title: "Python subprocess lifecycle"
id: hpr-process-01
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://docs.python.org/3/library/subprocess.html
source_domain: docs.python.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# Python subprocess lifecycle

The high-level run API supports argv, captured streams and timeout handling; lower-level Popen requires explicit cleanup. Closing or timing out one subprocess is not a general guarantee about its descendants. Runner design needs bounded waits and ownership-aware teardown.

Supporting excerpt: If the timeout expires, the child process will be killed and waited for.

Actually opened 2026-10-29. Python current page reports 3.15.2; Java page is explicitly JDK25. Mechanisms must be checked against the runner's runtime, not blindly version-transferred.

Coverage Q8/Q9, R-DEBUG-1 sections 10/11/13, D19/D20. No process-tree integration test performed.
