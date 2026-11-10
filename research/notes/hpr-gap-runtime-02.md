---
title: "GDB qCRC: CRC32 заданного диапазона"
id: hpr-gap-runtime-02
tags: [luch-gdb-integration-b64a7f, gdb-research, gap-fetch]
created: 2026-11-10T00:00:00Z
source: https://sourceware.org/gdb/current/onlinedocs/gdb.html/General-Query-Packets.html
source_domain: sourceware.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 18
---

# GDB qCRC: CRC32 заданного диапазона

Прочитан 2026-11-10, current manual §E.5, packet `qCRC:addr,length`. Stub вычисляет CRC-32 IEEE802.3 для заданного блока, seed0xffffffff, MSB-first; ответ содержит CRC. Документ отдельно отличает порядок вычисления от CRC separate debug files. Поэтому checksum-match — сравнение контрольных сумм диапазона, а не сохранение всех байтов на хосте и не криптографическое доказательство происхождения firmware. В журнале проверки нужен фактически применённый метод и покрытые адреса/размеры, даже если пользовательская команда называется compare-sections.

Связь: CG-04; R-DEBUG-1 §§7,10,13; D17. Никакой wire/probe execution этой карточкой не заявлен; implementation stub отдельно не проверена.
