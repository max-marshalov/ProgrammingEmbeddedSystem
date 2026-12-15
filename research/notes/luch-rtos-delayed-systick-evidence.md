---
title: Luch RTOS delayed SysTick evidence
id: luch-rtos-delayed-systick-evidence
tags:
- luch-rtos-gaps-92d957
created: '2026-12-08T09:00:11.161958Z'
source: https://www.st.com/resource/en/programming_manual/pm0214-stm32-cortexm4-mcus-and-mpus-programming-manual-stmicroelectronics.pdf
status: draft
type: source-analysis
deprecated: false
---

PM0214 описывает одно состояние pending для SysTick. До компенсации пять переходов COUNTFLAG под PRIMASK давали один вход в обработчик и прирост `k.now()` на один тик. В текущем порте обработчик читает TIM2: [тот же опыт в QEMU](../runs/luch-rtos-gaps-92d957/check-delayed-tick.sh) показывает пять переходов и пять тиков. [Регрессия сроков](../../examples/luch-rtos/tests/delayed-tick.sh) дополнительно проверяет сон, таймаут очереди и пропуски периодического таймера: `[5,5,1,1,4,3,1]`.
