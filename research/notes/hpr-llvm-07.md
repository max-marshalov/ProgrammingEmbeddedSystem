---
title: "llvm-dwarfdump — verify, source and variable coverage options"
id: hpr-llvm-07
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://llvm.org/docs/CommandGuide/llvm-dwarfdump.html
source_domain: llvm.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
read_status: relevant-sections-read
---

# llvm-dwarfdump — verify, source and variable coverage options

llvm-dwarfdump разбирает debug sections; verify проверяет структурные связи DIE и диапазоны, а section dumps дают проверяемые данные. Statistics и variable coverage полезны для оценки полноты. Успешная структурная проверка не подтверждает остановку target или истинность показанного значения. Набор опций меняется по версии; runner должен фиксировать поддержанные команды, артефакт и exit status.

Короткая опорная цитата: «Verify the structure of the DWARF information».

Связь: R-DEBUG-1 §§7, 13; D02, D10, D11, D18, D19.

Метод: relevant sections открыты через web tool; карточка не является полной копией страницы. Доступ проверен 2026-10-29.
