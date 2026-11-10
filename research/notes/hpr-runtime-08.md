---
title: "GDB Continuing and Stepping"
id: hpr-runtime-08
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://sourceware.org/gdb/current/onlinedocs/gdb.html/Continuing-and-Stepping.html
source_domain: sourceware.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# GDB Continuing and Stepping

Source step останавливается по строкам и входит в функции с line information; next сохраняет исходный уровень стека, finish выполняет реальный возврат. Без line information step может пропустить функцию, тогда нужен stepi или явный step-mode. Документ также допускает остановку по breakpoint/signal раньше запрошенного шага. Поэтому каждый тест проверяет фактическую причину, frame и PC, а не только успешность команды или монотонность номера строки.

> Execute one machine instruction, then stop

Источник: [GDB Continuing and Stepping](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Continuing-and-Stepping.html). Прочитан 2026-10-29 через web tool; версия: current/master manual; local version compatibility untested.

Связь с R-DEBUG-1: разделы 5, 9, 13; D03, D04, D05, D06, D08, D09.
Группа происхождения: gdb; страницы одного проекта не считаются независимым consensus. Аппаратная проверка не выполнялась.
