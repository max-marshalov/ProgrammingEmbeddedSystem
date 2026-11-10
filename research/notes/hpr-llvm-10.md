---
title: "Clang Users Manual — controlling debug information"
id: hpr-llvm-10
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://clang.llvm.org/docs/UsersManual.html
source_domain: clang.llvm.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
read_status: relevant-sections-read
---

# Clang Users Manual — controlling debug information

Clang документирует g0, gline-tables-only и полноценную debug information. Line-tables-only допускает stack traces с именами функций, файлами и строками, но не описывает locals и parameters. Следовательно, P0 нельзя отвергать по одному названию режима. Проверять нужно фактическую полноту symbols/lines/unwind, а full P1 требует дополнительных описаний. Это поведение Clang driver, не любого custom emitter.

Короткая опорная цитата: «Generate line number tables only.».

Связь: R-DEBUG-1 §§7, 8; D01, D02, D07, D11.

Метод: relevant sections открыты через web tool; карточка не является полной копией страницы. Доступ проверен 2026-10-29.
