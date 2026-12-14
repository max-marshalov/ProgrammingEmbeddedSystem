---
title: Luch debugger - LLVM 23.1.0, Source Level Debugging
id: luch-debugger-llvm-2310-source-level-debugging
tags:
- luch-debugger-main-aab96f
created: '2026-12-07T12:06:09.920703Z'
source: https://releases.llvm.org/23.1.0/docs/SourceLevelDebugging.html
status: draft
type: source-analysis
tier: institutional
content_type: docs
deprecated: false
---

`#dbg_declare` описывает адрес исходной переменной, обычно слот `alloca`. Frontend создаёт запись в месте объявления. В результате оптимизации у переменной могут остаться отдельные интервалы доступности. Начать со скалярных слотов при `-O0`, проверить значение после инициализации и после изменения.