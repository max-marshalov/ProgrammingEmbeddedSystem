---
title: "GDB Commands to Specify Files"
id: hpr-runtime-10
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://sourceware.org/gdb/current/onlinedocs/gdb.html/Files.html
source_domain: sourceware.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# GDB Commands to Specify Files

file связывает исполняемый файл и символы на хосте; symbol-file может менять только символическую информацию, а add-symbol-file обслуживает дополнительные объекты с адресами. Смена symbols инвалидирует связанное состояние breakpoints/displays. Чтение ELF командой file само по себе не является программированием target. Для launch и attach нужно явно разделять загрузку symbols и запись образа, сохраняя соответствие фактическим адресам и выбранной прошивке.

> Read symbol table information from file

Источник: [GDB Commands to Specify Files](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Files.html). Прочитан 2026-10-29 через web tool; версия: current/master manual; local version compatibility untested.

Связь с R-DEBUG-1: разделы 7, 10; D17, D19.
Группа происхождения: gdb; страницы одного проекта не считаются независимым consensus. Аппаратная проверка не выполнялась.
