---
title: "LLVM Key Instructions debug info"
id: hpr-llvm-08
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://llvm.org/docs/KeyInstructionsDebugInfo.html
source_domain: llvm.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
read_status: relevant-sections-read
---

# LLVM Key Instructions debug info

Key Instructions пытается улучшить расположение is_stmt через source atoms и ranked instructions, чтобы source attribution и удобный шаг не совпадали автоматически. Функция требует поддержки frontend и backend и не включается простым наличием строк. Для первоначального O0-профиля это возможное последующее улучшение, а не обязательное условие. Документ явно обсуждает ограничения и поведение конкретных debuggers.

Короткая опорная цитата: «O0 isn’t a key use-case».

Связь: R-DEBUG-1 §§5, 8, 13; D02, D05, D08.

Метод: relevant sections открыты через web tool; карточка не является полной копией страницы. Доступ проверен 2026-10-29.
