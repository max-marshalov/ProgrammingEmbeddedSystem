---
title: "OpenOCD Target Events"
id: hpr-runtime-13
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://openocd.org/doc/html/CPU-Configuration.html
source_domain: openocd.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# OpenOCD Target Events

gdb-attach вызывается до target-коммуникации GDB и по умолчанию останавливает ядро; server hooks могут менять reset и другие действия. Flash erase/write имеют отдельные события и стандартные reset-последовательности. Поэтому отсутствие reset/load в клиентском script недостаточно для доказательства ненавязчивого attach: нужна проверка target config и server log. Halt также влияет на исполняемую систему; подключение без перепрограммирования не означает отсутствие остановки.

> When GDB connects.

Источник: [OpenOCD Target Events](https://openocd.org/doc/html/CPU-Configuration.html). Прочитан 2026-10-29 через web tool; версия: current/master manual; local version compatibility untested.

Связь с R-DEBUG-1: разделы 10, 11; D16, D19.
Группа происхождения: openocd; страницы одного проекта не считаются независимым consensus. Аппаратная проверка не выполнялась.
