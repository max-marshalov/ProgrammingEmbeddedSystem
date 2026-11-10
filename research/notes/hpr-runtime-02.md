---
title: "GDB/MI Result Records"
id: hpr-runtime-02
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Result-Records.html
source_domain: sourceware.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# GDB/MI Result Records

Результаты ^done и ^running считаются эквивалентными подтверждениями команды; факт возобновления потока определяется отдельным *running. Ни один результат не доказывает достижение контрольной точки. Для теста continue/step сначала проверяется успешность команды, затем состояние и причина остановки, адрес и frame. Ошибка ^error имеет собственные msg/code; её нельзя трактовать как отсутствие аппаратуры без анализа сообщения.

> This result record is equivalent to

Источник: [GDB/MI Result Records](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Result-Records.html). Прочитан 2026-10-29 через web tool; версия: current/master manual; local version compatibility untested.

Связь с R-DEBUG-1: разделы 11; D03, D19.
Группа происхождения: gdb; страницы одного проекта не считаются независимым consensus. Аппаратная проверка не выполнялась.
