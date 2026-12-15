---
title: Luch RTOS priority donation lifetime
id: luch-rtos-priority-donation-lifetime
tags:
- luch-rtos-kernel-a0aa2f
created: '2026-12-08T08:18:05.491537Z'
source: https://www.qnx.com/developers/docs/8.0/com.qnx.doc.neutrino.sys_arch/topic/ipc_Priority_inheritance_messages.html
status: draft
type: source-analysis
deprecated: false
---

QNX uses message-driven inheritance. The Luch concept requires a bounded worker slot with generation validation and withdrawal of the client donation at timeout; an accepted request remains busy until its matching late reply. Mutex and call edges participate in one effective-priority calculation.