---
title: "GDB Frames in Python"
id: hpr-runtime-07
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://sourceware.org/gdb/current/onlinedocs/gdb.html/Frames-In-Python.html
source_domain: sourceware.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# GDB Frames in Python

Frame представляет конкретный кадр и перестаёт быть пригодным, когда этот кадр исчезает. API позволяет читать caller через older, позицию через find_sal, переменную через read_var и причину остановки unwind. Значение read_var выбирается с учётом блока текущего PC либо явно переданного блока. Runner должен заново получать frames после исполнения, проверять is_valid и не выдавать сохранённое значение из прошлого кадра за текущее.

> only valid while its corresponding frame exists

Источник: [GDB Frames in Python](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Frames-In-Python.html). Прочитан 2026-10-29 через web tool; версия: current/master manual; local version compatibility untested.

Связь с R-DEBUG-1: разделы 8, 9, 11, 13; D07, D11, D12, D15.
Группа происхождения: gdb; страницы одного проекта не считаются независимым consensus. Аппаратная проверка не выполнялась.
