---
title: Luch RTOS Zephyr coredump
id: luch-rtos-zephyr-coredump
tags:
- luch-rtos-diagnostics-6ea8ae
created: '2026-12-07T15:00:41.440346Z'
source: https://docs.zephyrproject.org/latest/services/debugging/coredump.html
status: draft
type: source-analysis
deprecated: false
---

Zephyr сохраняет регистры и выбранную память при фатальной ошибке. Режим посмертной отладки GDB требует дампа, соответствующего ELF и сервера чтения. Экспорт истории сам по себе даёт только офлайн-диагностику истории.