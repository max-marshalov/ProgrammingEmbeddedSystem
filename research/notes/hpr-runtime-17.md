---
title: "QEMU Generic Loader"
id: hpr-runtime-17
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://www.qemu.org/docs/master/system/generic-loader.html
source_domain: www.qemu.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# QEMU Generic Loader

Generic loader умеет raw и ELF. Для raw addr обязателен; для ELF адрес берётся из формата, addr игнорируется. cpu-num одновременно выбирает адресное пространство и устанавливает PC; без него загрузка сама PC не меняет. Это не является полной инициализацией Cortex-M SP/VTOR и reset-состояния. Прямой loader с cpu-num нельзя без проверки считать эквивалентом аппаратному reset или контракту cLab. Страница master обозначена QEMU 11.1.50.

> and no CPU will have its PC set.

Источник: [QEMU Generic Loader](https://www.qemu.org/docs/master/system/generic-loader.html). Прочитан 2026-10-29 через web tool; версия: current/master manual; local version compatibility untested.

Связь с R-DEBUG-1: разделы 7, 10; D17, D18.
Группа происхождения: qemu; страницы одного проекта не считаются независимым consensus. Аппаратная проверка не выполнялась.
