---
title: Luch debugger - LLVM 23.1.0, llvm-dwarfdump
id: luch-debugger-llvm-2310-llvm-dwarfdump
tags:
- luch-debugger-main-aab96f
created: '2026-12-07T12:06:11.177255Z'
source: https://releases.llvm.org/23.1.0/docs/CommandGuide/llvm-dwarfdump.html
status: draft
type: source-analysis
tier: institutional
content_type: docs
deprecated: false
---

`--verify` проверяет структуру DWARF. Дампы `--debug-line`, `--debug-info`, `--debug-frame` и поиск по адресу позволяют проверить содержимое окончательного ELF. Потребовать строки и функции именно из тестовой программы, правильную пару адрес–исходник и рабочий `bt`.