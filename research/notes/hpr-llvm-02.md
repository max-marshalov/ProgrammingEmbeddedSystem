---
title: "LLVM Language Reference — specialized debug metadata"
id: hpr-llvm-02
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://llvm.org/docs/LangRef.html
source_domain: llvm.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
read_status: relevant-sections-read
---

# LLVM Language Reference — specialized debug metadata

LangRef определяет DICompileUnit, DISubprogram, DIBasicType, DILocalVariable, DILexicalBlock и DILocation. Размеры DI types и encoding описывают исходный тип, не автоматически SSA representation; bool в памяти требует правильного размера. Lexical blocks обычно distinct. Обязательная связь DILocation со scope позволяет проверять принадлежность инструкции. Поля current API необходимо сопоставить с закреплённой версией.

Короткая опорная цитата: «The `scope:` field is mandatory».

Связь: R-DEBUG-1 §§5, 8; D10, D11, D14.

Метод: relevant sections открыты через web tool; карточка не является полной копией страницы. Доступ проверен 2026-10-29.
