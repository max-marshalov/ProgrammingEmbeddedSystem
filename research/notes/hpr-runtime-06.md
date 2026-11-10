---
title: "GDB Events in Python"
id: hpr-runtime-06
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://sourceware.org/gdb/current/onlinedocs/gdb.html/Events-In-Python.html
source_domain: sourceware.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# GDB Events in Python

GDB Python предоставляет registries событий stop, continue и exit и отдельные классы для breakpoint/signal событий. StopEvent.details передаёт сведения, согласованные с MI; finish может добавить значение возврата. В runner можно использовать события вместо разбора human CLI, но сначала необходимо проверить наличие Python и конкретных API в принятой сборке. Обработчики регистрируются и снимаются явно, чтобы повторные тесты не накапливали subscriptions.

> identical to the corresponding MI output

Источник: [GDB Events in Python](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Events-In-Python.html). Прочитан 2026-10-29 через web tool; версия: current/master manual; local version compatibility untested.

Связь с R-DEBUG-1: разделы 11, 13; D02, D06, D19.
Группа происхождения: gdb; страницы одного проекта не считаются независимым consensus. Аппаратная проверка не выполнялась.
