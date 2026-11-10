---
title: "GDB Breakpoints in Python"
id: hpr-runtime-21
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://sourceware.org/gdb/current/onlinedocs/gdb.html/Breakpoints-In-Python.html
source_domain: sourceware.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# GDB Breakpoints in Python

Python Breakpoint поддерживает explicit source/function/line, аппаратный тип и temporary флаг. После срабатывания temporary breakpoint объект удаляется, и дальнейшее обращение может завершиться ошибкой. Runner должен сохранить ожидаемые идентификаторы до исполнения и проверять событие остановки, не читая удалённый объект как живой. Explicit locations упрощают однозначный выбор файла/функции без самодельного CLI parser; наличие API проверяется по версии сборки GDB.

> Temporary breakpoints are deleted after they have been hit.

Источник: [GDB Breakpoints in Python](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Breakpoints-In-Python.html). Прочитан 2026-10-29 через web tool; версия: current/master manual; local version compatibility untested.

Связь с R-DEBUG-1: разделы 11, 13; D01, D02, D19.
Группа происхождения: gdb; страницы одного проекта не считаются независимым consensus. Аппаратная проверка не выполнялась.
