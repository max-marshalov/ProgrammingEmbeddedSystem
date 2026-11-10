---
title: "GDB/MI Async Records"
id: hpr-runtime-03
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Async-Records.html
source_domain: sourceware.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# GDB/MI Async Records

GDB различает breakpoint-hit, function-finished, end-stepping-range, signal-received и другие причины. *running может приходить несколько раз, поэтому один event не равен одному запросу. *stopped содержит thread-id и сведения об остановленных потоках; frame/core могут зависеть от события. Runner должен проверять конкретный stop reason и выбранный контекст и быть устойчивым к дополнительным уведомлениям, а не считать любое SIGTRAP успехом теста.

> may emit this notification several times

Источник: [GDB/MI Async Records](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Async-Records.html). Прочитан 2026-10-29 через web tool; версия: current/master manual; local version compatibility untested.

Связь с R-DEBUG-1: разделы 11, 13; D02, D06, D19.
Группа происхождения: gdb; страницы одного проекта не считаются независимым consensus. Аппаратная проверка не выполнялась.
