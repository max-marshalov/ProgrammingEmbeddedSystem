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

PM0214 описывает одно состояние pending для SysTick. В QEMU пять переходов COUNTFLAG под PRIMASK дали прирост k.now() на один тик. Скрипт в research/runs/luch-rtos-gaps-92d957/check-delayed-tick.sh.