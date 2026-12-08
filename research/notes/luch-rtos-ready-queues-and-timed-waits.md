---
title: Luch RTOS ready queues and timed waits
id: luch-rtos-ready-queues-and-timed-waits
tags:
- luch-rtos-kernel-a0aa2f
created: '2026-12-08T08:18:05.072086Z'
source: https://micrium.atlassian.net/wiki/spaces/osiiidoc/pages/132450/About+the+Ready+List
status: draft
type: source-analysis
deprecated: false
---

Micrium documents a head/tail ready list at each priority. For Luch keep running tasks linked, insert wakeups at the tail and rotate only on yield. A timeout and a signal compete under the same kernel lock. Validate both event orders and equal-priority FIFO.