---
title: "llvm-objcopy: raw binary сохраняет образ, а не символы"
id: "hpr-arm-05"
tags: ["luch-gdb-integration-b64a7f", "gdb-research"]
created: "2026-10-29T00:00:00Z"
source: "https://llvm.org/docs/CommandGuide/llvm-objcopy.html"
source_domain: "llvm.org"
tier: "ground_truth"
content_type: "docs"
type: "raw"
status: "review"
fetch_provider: "web-tool"
utility_score: 14
---

# llvm-objcopy: raw binary сохраняет образ, а не символы

LLVM описывает binary output как сырой образ памяти входного файла, начинающийся с первой загружаемой секции. Символы и релокации удаляются. Для проекта это подтверждает необходимость сохранять ELF с DWARF отдельно от BIN и получать пару из одной линковки. Состав загружаемых секций, LMA и возможные промежутки проверяются по финальному ELF; расширение файла само по себе не подтверждает формат.

Поддержка: «Symbols and relocation information will be discarded.».

Граница: Current documentation; exact options and section behavior must match pinned executable.

R-DEBUG-1: разделы 7, 13; D17, D18.
