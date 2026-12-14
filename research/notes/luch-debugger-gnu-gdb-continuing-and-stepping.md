---
title: Luch debugger - GNU GDB, Continuing and Stepping
id: luch-debugger-gnu-gdb-continuing-and-stepping
tags:
- luch-debugger-main-aab96f
created: '2026-12-07T12:06:15.376892Z'
source: https://sourceware.org/gdb/current/onlinedocs/gdb.html/Continuing-and-Stepping.html
status: draft
type: source-analysis
tier: institutional
content_type: docs
deprecated: false
---

`step` может войти в вызов с отладочной информацией, `next` выполняет вызов и остаётся в текущем кадре, `finish` возвращает управление вызывающему. Три обычные Luch-функции в двух модулях; проверить ожидаемые файл, диапазон строк, имя кадра и скаляр после каждого перехода.