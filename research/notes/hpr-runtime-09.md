---
title: "GDB Setting Breakpoints"
id: hpr-runtime-09
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://sourceware.org/gdb/current/onlinedocs/gdb.html/Set-Breaks.html
source_domain: sourceware.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# GDB Setting Breakpoints

Breakpoint может разрешиться в несколько адресов, а аппаратные слоты ограничены; next и finish также используют внутренние точки. Автовыбор hardware/software зависит от карты памяти. Software breakpoint обычно заменяет инструкцию при возобновлении и восстанавливает её после остановки; это важно для проверки неизменяемых диапазонов прошивки. Тесты должны фиксировать номер и location реально сработавшей точки и освобождать ресурсы между шагами.

> limited number of breakpoints

Источник: [GDB Setting Breakpoints](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Set-Breaks.html). Прочитан 2026-10-29 через web tool; версия: current/master manual; local version compatibility untested.

Связь с R-DEBUG-1: разделы 10, 11, 13; D01, D02, D05, D06, D19.
Группа происхождения: gdb; страницы одного проекта не считаются независимым consensus. Аппаратная проверка не выполнялась.
