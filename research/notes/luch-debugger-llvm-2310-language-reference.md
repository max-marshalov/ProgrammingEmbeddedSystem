---
title: Luch debugger - LLVM 23.1.0, Language Reference
id: luch-debugger-llvm-2310-language-reference
tags:
- luch-debugger-main-aab96f
created: '2026-12-07T12:06:10.613674Z'
source: https://releases.llvm.org/23.1.0/docs/LangRef.html#dilocation
status: draft
type: source-analysis
tier: institutional
content_type: docs
deprecated: false
---

`DILocation` привязана к области. `DISubprogram` различает `name` и `linkageName`, `DILexicalBlock` описывает вложенную область, `DILocalVariable.arg` задаёт номер параметра. Проверить одинаковые имена в разных модулях и видимость затенённой переменной на разных остановах.