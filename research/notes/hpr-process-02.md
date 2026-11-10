---
title: "Java Process streams and wait"
id: hpr-process-02
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/Process.html
source_domain: docs.oracle.com
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# Java Process streams and wait

JVM Process streams can deadlock when input/output is not drained promptly. Losing the Process object does not terminate the child. A Kotlin/JVM runner needs concurrent stream readers, deadlines and explicit shutdown of its own processes.

Supporting excerpt: failure to promptly write the input stream or read the output stream

Actually opened 2026-10-29. Python current page reports 3.15.2; Java page is explicitly JDK25. Mechanisms must be checked against the runner's runtime, not blindly version-transferred.

Coverage Q8/Q9, R-DEBUG-1 sections 10/11/13, D19/D20. No process-tree integration test performed.
