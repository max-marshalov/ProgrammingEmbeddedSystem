---
title: "OpenOCD GDB Integration"
id: hpr-runtime-12
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://openocd.org/doc/html/GDB-and-OpenOCD.html
source_domain: openocd.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# OpenOCD GDB Integration

OpenOCD работает как GDB remote server; руководство предпочитает extended-remote, поддерживает TCP/pipe и отдельно описывает load. Клиент должен быть собран с поддержкой целевого CPU. Сервер сообщает карту памяти и часть возможностей, но лимиты hardware breakpoints/watchpoints иногда задаются по обнаруженной конфигурации. Пример SRAM запуска не является универсальной reset-последовательностью для конкретного STM32. Это механизм и параметры, проверяемые в G0 на реальном probe.

> built to know about the target CPU

Источник: [OpenOCD GDB Integration](https://openocd.org/doc/html/GDB-and-OpenOCD.html). Прочитан 2026-10-29 через web tool; версия: current/master manual; local version compatibility untested.

Связь с R-DEBUG-1: разделы 3, 10, 13; D01, D16, D17.
Группа происхождения: openocd; страницы одного проекта не считаются независимым consensus. Аппаратная проверка не выполнялась.
