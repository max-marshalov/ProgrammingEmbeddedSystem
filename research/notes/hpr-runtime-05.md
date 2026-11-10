---
title: "GDB/MI Input Syntax"
id: hpr-runtime-05
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Input-Syntax.html
source_domain: sourceware.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# GDB/MI Input Syntax

Команда MI состоит из необязательного цифрового token, операции, options и параметров; параметры с пробелами и специальными символами требуют C-string quoting. Разделитель -- отделяет options от параметров, в том числе начинающихся с дефиса. CLI допускается внутри MI, но имеет иной формат ответа. Это основание для структурированного argv/MI encoder и fixtures с пробелами в пути, а не для склейки shell-команд.

> any sequence of digits

Источник: [GDB/MI Input Syntax](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Input-Syntax.html). Прочитан 2026-10-29 через web tool; версия: current/master manual; local version compatibility untested.

Связь с R-DEBUG-1: разделы 10, 11; D10, D19.
Группа происхождения: gdb; страницы одного проекта не считаются независимым consensus. Аппаратная проверка не выполнялась.
