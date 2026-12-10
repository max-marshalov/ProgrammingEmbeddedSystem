---
title: Luch debugger - GNU GDB, Unsupported Languages
id: luch-debugger-gnu-gdb-unsupported-languages
tags:
- luch-debugger-main-aab96f
created: '2026-12-07T12:06:15.914441Z'
source: https://sourceware.org/gdb/current/onlinedocs/gdb.html/Unsupported-Languages.html
status: draft
type: source-analysis
tier: institutional
content_type: docs
deprecated: false
---

При автоматическом выборе языка GDB использует `minimal` для неподдерживаемого языка. Простые операции близки к C/assembler. Зафиксировать `show language` на ARM GDB, проверить `info args`, `info locals` и `print` для простого имени. Watch-выражения с синтаксисом Luch потребуют отдельного решения.