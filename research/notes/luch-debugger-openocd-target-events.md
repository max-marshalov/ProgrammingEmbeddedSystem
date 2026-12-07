---
title: Luch debugger - OpenOCD, Target Events
id: luch-debugger-openocd-target-events
tags:
- luch-debugger-main-aab96f
created: '2026-12-07T12:06:16.447998Z'
source: https://openocd.org/doc/html/CPU-Configuration.html
status: draft
type: source-analysis
tier: institutional
content_type: docs
deprecated: false
---

`gdb-attach` вызывается перед общением GDB с целью; обработчик по умолчанию останавливает ядро. Flash- и reset-события могут менять состояние. Для подключения к существующему образу проверить команды и эффективные обработчики. Останов ядра допустим по явному контракту; reset, повторная загрузка и перепрошивка относятся к отдельному сценарию запуска.