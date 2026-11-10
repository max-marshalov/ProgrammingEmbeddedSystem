---
title: "OpenOCD Server Configuration"
id: hpr-runtime-14
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://openocd.org/doc-release/html/Server-Configuration.html
source_domain: openocd.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# OpenOCD Server Configuration

Release manual описывает порты, карту памяти и разрешение flash programming. Переданная карта позволяет GDB выбирать аппаратные точки во flash и использовать load для записи. Flash programming по умолчанию разрешён, поэтому отдельный attach-профиль может дополнительно запретить его на сервере. Здесь использована release-страница с underscore command spelling: dev URL временно вернул 503. Синтаксис следует проверить на установленной версии, а не смешивать варианты руководств.

> Default behaviour is enable.

Источник: [OpenOCD Server Configuration](https://openocd.org/doc-release/html/Server-Configuration.html). Прочитан 2026-10-29 через web tool; версия: release manual; spelling needs local verification.

Связь с R-DEBUG-1: разделы 10; D01, D16, D19.
Группа происхождения: openocd; страницы одного проекта не считаются независимым consensus. Аппаратная проверка не выполнялась.
