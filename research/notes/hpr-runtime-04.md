---
title: "GDB/MI Program Execution"
id: hpr-runtime-04
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Program-Execution.html
source_domain: sourceware.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# GDB/MI Program Execution

Документ задаёт continue, step/next, инструкционные варианты, finish и interrupt. -exec-finish действительно выполняет программу до выхода из текущей функции, а -exec-return немедленно меняет стек без исполнения. Поэтому подмена finish командой return делает проверку недостоверной. Примеры interrupt содержат исторические token-связи; общий parser всё равно должен следовать Output Syntax и поддерживать события без token. Эта страница описывает команды, не совместимость конкретного target.

> Doesn’t execute the inferior.

Источник: [GDB/MI Program Execution](https://sourceware.org/gdb/current/onlinedocs/gdb.html/GDB_002fMI-Program-Execution.html). Прочитан 2026-10-29 через web tool; версия: current/master manual; local version compatibility untested.

Связь с R-DEBUG-1: разделы 9, 11, 13; D03, D04, D05, D06, D09.
Группа происхождения: gdb; страницы одного проекта не считаются независимым consensus. Аппаратная проверка не выполнялась.
