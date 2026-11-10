---
title: "GDB remote.c: compare-sections LMA и CRC fallback"
id: hpr-gap-runtime-03
tags: [luch-gdb-integration-b64a7f, gdb-research, gap-fetch]
created: 2026-11-10T00:00:00Z
source: https://gnu.googlesource.com/binutils-gdb/+/d01e823438c7dc264d6885fbbfeace4d8955dcb7/gdb/remote.c
source_domain: gnu.googlesource.com
tier: ground_truth
content_type: code
type: raw
status: review
fetch_provider: web-tool
utility_score: 18
---

# GDB remote.c: compare-sections LMA и CRC fallback

Прочитан 2026-11-10 код GNU mirror в commit `d01e823438c7dc264d6885fbbfeace4d8955dcb7`, blob `7dc057c056884ad5f42242b66757b4d871f1de3d`; это snapshot кода, не доказательство версии установленного GDB. `remote_target::verify_memory` сравнивает qCRC с host xcrc32, иначе вызывает simple_verify_memory. `compare_sections_command` выбирает SEC_LOAD, при-r ещё SEC_READONLY, пропускает пустые секции и использует **s->lma**. Поэтому match не следует переименовывать в полный byte readback. При VMA≠LMA нужна отдельная проверка исполнения по VMA.

Связь: CG-04; R-DEBUG-1 §§7,10,13; D17. Фактические remote packets и политика памяти конкретного сервера остаются execution-проверками.
