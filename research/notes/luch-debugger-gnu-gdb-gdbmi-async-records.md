---
title: Luch debugger - GNU GDB, GDB/MI Async Records
id: luch-debugger-gnu-gdb-gdbmi-async-records
tags:
- luch-debugger-main-aab96f
created: '2026-12-07T12:06:17.594692Z'
source: https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Async-Records.html
status: draft
type: source-analysis
tier: institutional
content_type: docs
deprecated: false
---

Командный ответ и событие `*stopped` содержат разные сведения. У остановки есть причина, у состояния выполнения возможны повторные извещения. Для будущего IDE получать кадр после `*stopped`, очищать устаревшие значения при возобновлении; готовность утилиты CLI проверяется независимо.