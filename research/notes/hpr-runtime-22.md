---
title: "GDB MI Asynchronous and Non-stop Modes"
id: hpr-runtime-22
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://sourceware.org/gdb/current/onlinedocs/gdb.html/Asynchronous-and-non_002dstop-modes.html
source_domain: sourceware.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# GDB MI Asynchronous and Non-stop Modes

MI async preference задаётся до запуска или attach; фактическую поддержку можно узнать через list-target-features. В foreground режиме GDB ожидает остановки перед обработкой следующих команд, а background позволяет принимать часть команд во время выполнения. Стек работающего потока недоступен; даже чтение памяти и изменение точек зависит от target. Это объясняет, почему возврат команды continue не эквивалентен остановке guest, и требует явного режима и state machine runner.

> before either running the executable or attaching

Источник: [GDB MI Asynchronous and Non-stop Modes](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Asynchronous-and-non_002dstop-modes.html). Прочитан 2026-10-29 через web tool; версия: current/master manual; local version compatibility untested.

Связь с R-DEBUG-1: разделы 10, 11, 13; D03, D19, D20.
Группа происхождения: gdb; страницы одного проекта не считаются независимым consensus. Аппаратная проверка не выполнялась.
