---
title: "AAELF32: Thumb symbols и адреса функций"
id: "hpr-arm-03"
tags: ["luch-gdb-integration-b64a7f", "gdb-research"]
created: "2026-10-29T00:00:00Z"
source: "https://github.com/ARM-software/abi-aa/blob/main/aaelf32/aaelf32.rst"
source_domain: "github.com"
tier: "ground_truth"
content_type: "docs"
type: "raw"
status: "review"
fetch_provider: "web-tool"
utility_score: 14
---

# AAELF32: Thumb symbols и адреса функций

Для STT_FUNC, адресующего Thumb-инструкцию, значение символа содержит установленный младший бит; при релокациях используется адрес инструкции без этого бита. Экспортируемые code symbols должны иметь тип STT_FUNC. Проверки breakpoint, symbol range и firmware readback обязаны различать представление function pointer и адрес байтов. Иначе нечётный символ можно ошибочно сравнить с чётным PC или загрузочным диапазоном.

Поддержка: «its value is the address of the instruction with bit zero set».

Граница: Arm ELF32 ABI main branch; actual symbol/emulator behavior needs validation.

R-DEBUG-1: разделы 3, 7, 10; D01, D17, D18.
