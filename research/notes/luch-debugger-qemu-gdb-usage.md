---
title: Luch debugger - QEMU, GDB usage
id: luch-debugger-qemu-gdb-usage
tags:
- luch-debugger-main-aab96f
created: '2026-12-07T12:06:13.023307Z'
source: https://www.qemu.org/docs/master/system/gdb.html
status: draft
type: source-analysis
tier: institutional
content_type: docs
deprecated: false
---

`-S` останавливает запуск гостя, `-gdb` задаёт канал, GDB подключается через `target remote`. Запустить существующий RAM-образ с двойной загрузкой BIN; локальный GDB читает ELF пары. Для завершения теста проверить причину остановки и адрес PC.