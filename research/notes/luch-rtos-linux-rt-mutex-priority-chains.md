---
title: Luch RTOS Linux RT mutex priority chains
id: luch-rtos-linux-rt-mutex-priority-chains
tags:
- luch-rtos-diagnostics-6ea8ae
created: '2026-12-07T15:00:48.908001Z'
source: https://docs.kernel.org/locking/rt-mutex-design.html
status: draft
type: source-analysis
deprecated: false
---

Нужно связать ожидание высокоприоритетной задачи с конкретным владельцем ресурса и исполнением промежуточного потока, которое препятствует исполнению владельца.