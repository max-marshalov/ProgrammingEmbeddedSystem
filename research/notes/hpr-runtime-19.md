---
title: "GDB Connecting to Remote Targets"
id: hpr-runtime-19
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://sourceware.org/gdb/current/onlinedocs/gdb.html/Connecting.html
source_domain: sourceware.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# GDB Connecting to Remote Targets

Remote и extended-remote различаются жизненным циклом соединения и командами запуска. При target remote run не поддерживается, но continue/step применимы к уже существующему target. В обоих случаях file задаёт executable на хосте; файлы символов должны соответствовать target. Для bare-metal нельзя переносить все примеры gdbserver с процессами на OpenOCD. Профиль обязан описывать проверенный transport/server protocol и порядок connect/load/resume.

> The run command is not supported.

Источник: [GDB Connecting to Remote Targets](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Connecting.html). Прочитан 2026-10-29 через web tool; версия: current/master manual; local version compatibility untested.

Связь с R-DEBUG-1: разделы 10; D16, D17, D19.
Группа происхождения: gdb; страницы одного проекта не считаются независимым consensus. Аппаратная проверка не выполнялась.
