---
title: Luch debugger - OpenOCD, GDB and OpenOCD
id: luch-debugger-openocd-gdb-and-openocd
tags:
- luch-debugger-main-aab96f
created: '2026-12-07T12:06:17.013196Z'
source: https://openocd.org/doc/html/GDB-and-OpenOCD.html
status: draft
type: source-analysis
tier: institutional
content_type: docs
deprecated: false
---

Нужен клиент, собранный с ARM; карта памяти направляет работу breakpoint и команды `load` для flash. Число аппаратных точек зависит от цели. После проверки идентичности ELF и прошитого образа установить на F427 одну точку в flash, оставить ресурс на временную точку шага, проверить строку и локальную переменную.