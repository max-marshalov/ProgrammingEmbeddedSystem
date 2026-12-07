---
title: Luch debugger - GNU GDB, Debug Adapter Protocol
id: luch-debugger-gnu-gdb-debug-adapter-protocol
tags:
- luch-debugger-main-aab96f
created: '2026-12-07T12:06:18.193429Z'
source: https://sourceware.org/gdb/current/onlinedocs/gdb.html/Debug-Adapter-Protocol.html
status: draft
type: source-analysis
tier: institutional
content_type: docs
deprecated: false
---

У GDB есть DAP, `program` задаёт локальную программу с символами, в remote attach адрес подключения задаётся отдельно. После CLI проверить поддержку DAP в поставляемой сборке GDB и возможность remote attach. Адаптер может переиспользовать действующую конфигурацию запуска.