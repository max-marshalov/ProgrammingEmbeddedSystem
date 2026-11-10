---
title: "QEMU STM32 Machines"
id: hpr-runtime-18
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://www.qemu.org/docs/master/system/arm/stm32.html
source_domain: www.qemu.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# QEMU STM32 Machines

netduinoplus2 моделирует STM32F405RGT6, а не SDK-1.1M/F407 целиком. Руководство перечисляет частичную поддержку RCC только reset/enable и отсутствующие GPIO, DMA, watchdog, flash-interface и ряд других устройств. Поэтому старую формулировку «RCC не моделируется» нужно сузить до проверенных свойств и версии, а результаты эмуляции не переносить на периферию платы. Само наличие Cortex-M4F не подтверждает совместимость всех startup и memory layout.

> STM32F405RGT6 microcontroller

Источник: [QEMU STM32 Machines](https://www.qemu.org/docs/master/system/arm/stm32.html). Прочитан 2026-10-29 через web tool; версия: current/master manual; local version compatibility untested.

Связь с R-DEBUG-1: разделы 3, 10, 13; D18, D19.
Группа происхождения: qemu; страницы одного проекта не считаются независимым consensus. Аппаратная проверка не выполнялась.
