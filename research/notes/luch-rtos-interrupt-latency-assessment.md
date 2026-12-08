---
title: Luch RTOS interrupt latency assessment
id: luch-rtos-interrupt-latency-assessment
tags:
- luch-rtos-gaps-92d957
created: '2026-12-08T09:00:11.698459Z'
source: https://github.com/FreeRTOS/FreeRTOS-Kernel/blob/main/portable/GCC/ARM_CM4F/port.c
status: draft
type: source-analysis
deprecated: false
---

Порт FreeRTOS CM4F использует BASEPRI и проверяет допустимые приоритеты. В Луче критические секции с PRIMASK уже работают. Чтобы решить, нужен ли другой механизм, следует измерить задержку срочного IRQ при прикладной нагрузке.