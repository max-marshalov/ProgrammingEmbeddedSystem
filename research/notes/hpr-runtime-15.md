---
title: "OpenOCD Reset Configuration"
id: hpr-runtime-15
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://openocd.org/doc/html/Reset-Configuration.html
source_domain: openocd.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# OpenOCD Reset Configuration

Reset зависит от платы, адаптера, проводки SRST/TRST и target handlers; reset halt/init требуют согласованной hardware-последовательности. Отсутствие reset-линии или изменение состояния периферии не устраняется универсальным набором GDB-команд. Для RAM-образа следует независимо подтвердить маршрут boot/startup после reset; руководство не обещает старт по адресу только что загруженного образа. Это основание сохранять отдельные board profiles и проверять их, а не наследовать F103 пример.

> Every system configuration may require a different reset configuration.

Источник: [OpenOCD Reset Configuration](https://openocd.org/doc/html/Reset-Configuration.html). Прочитан 2026-10-29 через web tool; версия: current/master manual; local version compatibility untested.

Связь с R-DEBUG-1: разделы 3, 10; D16, D19.
Группа происхождения: openocd; страницы одного проекта не считаются независимым consensus. Аппаратная проверка не выполнялась.
