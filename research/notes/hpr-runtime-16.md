---
title: "QEMU GDB Usage"
id: hpr-runtime-16
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://www.qemu.org/docs/master/system/gdb.html
source_domain: www.qemu.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
---

# QEMU GDB Usage

QEMU документирует обычный запуск -s/-S: gdbstub слушает соединение, а guest ждёт возобновления из GDB. Это противоречит обобщению, будто -S принципиально не работает; локальную проблему следует воспроизводить с учётом runner и режима async. TCG system emulation сообщает неограниченные аппаратные точки, поэтому QEMU не проверяет конечный лимит FPB/DWT физического STM32. Документация master — не доказательство конкретной установленной версии.

> will make QEMU not start the guest

Источник: [QEMU GDB Usage](https://www.qemu.org/docs/master/system/gdb.html). Прочитан 2026-10-29 через web tool; версия: current/master manual; local version compatibility untested.

Связь с R-DEBUG-1: разделы 10, 13; D01, D02, D19.
Группа происхождения: qemu; страницы одного проекта не считаются независимым consensus. Аппаратная проверка не выполнялась.
