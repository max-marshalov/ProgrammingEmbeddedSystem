---
title: "How to Update Debug Info — pass author rules and debugify"
id: hpr-llvm-05
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://llvm.org/docs/HowToUpdateDebugInfo.html
source_domain: llvm.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
read_status: relevant-sections-read
---

# How to Update Debug Info — pass author rules and debugify

Правила pass authors различают сохранение, объединение, намеренное удаление и remap locations. Простое копирование последней позиции ошибочно при неоднозначном происхождении. Debugify проверяет сохранность искусственно введённых данных, а режимы original preservation анализируют существующую информацию. Это дополнительная проверка transforms, а не доказательство правильного пользовательского source mapping или поведения GDB на STM32.

Короткая опорная цитата: «modules with existing DI will be skipped».

Связь: R-DEBUG-1 §§5, 8, 13; D02, D10, D15, D19.

Метод: relevant sections открыты через web tool; карточка не является полной копией страницы. Доступ проверен 2026-10-29.
