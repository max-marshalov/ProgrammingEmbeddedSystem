---
title: "llvm-readobj: machine-readable ELF inspection"
id: "hpr-arm-17"
tags: ["luch-gdb-integration-b64a7f", "gdb-research"]
created: "2026-10-29T00:00:00Z"
source: "https://llvm.org/docs/CommandGuide/llvm-readobj.html"
source_domain: "llvm.org"
tier: "ground_truth"
content_type: "docs"
type: "raw"
status: "review"
fetch_provider: "web-tool"
utility_score: 14
---

# llvm-readobj: machine-readable ELF inspection

llvm-readobj показывает sections, symbols, relocation entries, architecture-specific ARM attributes и unwind information; для ELF доступен JSON output style. Это потенциально устойчивее произвольного regex над человекочитаемым выводом при автоматизации D17/D18. Но команда чтения структуры не является проверкой semantic correctness DWARF, соответствия target bytes или качества source stepping. Использовать совместно с dwarfdump и GDB assertions.

Поддержка: «Display unwind information.».

Граница: Current command manual; JSON schema stability/version must be checked.

R-DEBUG-1: разделы 7, 13; D17, D18.
