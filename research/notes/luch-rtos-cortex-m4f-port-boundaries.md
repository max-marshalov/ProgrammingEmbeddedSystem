---
title: Luch RTOS Cortex M4F port boundaries
id: luch-rtos-cortex-m4f-port-boundaries
tags:
- luch-rtos-kernel-a0aa2f
created: '2026-12-08T08:18:05.930992Z'
source: https://github.com/weston-embedded/uC-OS2/blob/develop/Ports/ARM-Cortex-M/ARMv7-M/GNU/os_cpu_a.S
status: draft
type: source-analysis
deprecated: false
---

Compare the ARMv7-M port separation with the Luch target. PendSV saves callee-saved registers, retains per-task exception return and restores optional high FP registers for an extended frame. Test the FP path on real silicon with two concurrent task contexts. DWT measurements define observed intervals for a particular load.