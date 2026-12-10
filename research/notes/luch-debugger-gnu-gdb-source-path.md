---
title: Luch debugger - GNU GDB, Source Path
id: luch-debugger-gnu-gdb-source-path
tags:
- luch-debugger-main-aab96f
created: '2026-12-07T12:06:14.818604Z'
source: https://sourceware.org/gdb/current/onlinedocs/gdb.html/Source-Path.html
status: draft
type: source-analysis
tier: institutional
content_type: docs
deprecated: false
---

`set substitute-path` переписывает начальный каталог из отладочных данных и позволяет искать перенесённое дерево с той же структурой. Собрать в корне A, перенести дерево в B с пробелами и кириллицей, сверить конкретный текст и файл в `list`. Копия старого файла может ввести в заблуждение при обычном поиске `directory`.