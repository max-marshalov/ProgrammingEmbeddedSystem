---
title: "GDB Auto-loading Safe Path"
id: hpr-runtime-11
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://sourceware.org/gdb/current/onlinedocs/gdb.html/Auto_002dloading-safe-path.html
source_domain: sourceware.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# GDB Auto-loading Safe Path

GDB ограничивает автоматическое исполнение сопутствующих скриптов списком trusted paths; установка safe-path в / отключает защиту. Настройки можно задать до открытия ELF, а auto-load можно отключить для сеанса. Для воспроизводимых проверок предпочтительны явные сценарии и разрешённые конкретные пути вместо глобального доверия всему проекту. Это особенно важно, если runner открывает ELF из внешнего источника или повторно использует пользовательский каталог.

> directories trusted for loading files

Источник: [GDB Auto-loading Safe Path](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Auto_002dloading-safe-path.html). Прочитан 2026-10-29 через web tool; версия: current/master manual; local version compatibility untested.

Связь с R-DEBUG-1: разделы 10; D19, D20.
Группа происхождения: gdb; страницы одного проекта не считаются независимым consensus. Аппаратная проверка не выполнялась.
