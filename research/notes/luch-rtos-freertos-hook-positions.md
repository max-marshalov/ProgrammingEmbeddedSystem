---
title: Luch RTOS FreeRTOS hook positions
id: luch-rtos-freertos-hook-positions
tags:
- luch-rtos-diagnostics-6ea8ae
created: '2026-12-07T15:00:38.030924Z'
source: https://github.com/FreeRTOS/FreeRTOS-Kernel-Book/blob/main/ch12.md
status: draft
type: source-analysis
deprecated: false
---

Hooks выполняются до и после выбора текущей задачи. Отдельные hooks очереди отмечают переход к ожиданию. Для Луча следует фиксировать результат перехода и идентификаторы его участников.