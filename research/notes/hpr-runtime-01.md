---
title: "GDB/MI Output Syntax"
id: hpr-runtime-01
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Output-Syntax.html
source_domain: sourceware.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# GDB/MI Output Syntax

MI разделяет результаты команд, асинхронные и stream records; поддерживает вложенные tuples/lists и C-string escaping. Token результата соответствует запросу, но асинхронные события обычно не содержат token и сообщают общие изменения состояния. Поэтому stop нельзя привязывать к запросу только через token: нужен контекст inferior/thread, поколение исполнения и ожидаемое событие. Это документированное ограничение протокола, а не аппаратный тест.

> it is generally omitted.

Источник: [GDB/MI Output Syntax](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Output-Syntax.html). Прочитан 2026-10-29 через web tool; версия: current/master manual; local version compatibility untested.

Связь с R-DEBUG-1: разделы 11; D19, D20.
Группа происхождения: gdb; страницы одного проекта не считаются независимым consensus. Аппаратная проверка не выполнялась.
