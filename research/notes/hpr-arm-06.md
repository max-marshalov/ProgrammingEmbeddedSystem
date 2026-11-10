---
title: "LLD linker scripts: NOLOAD и SHF_ALLOC"
id: "hpr-arm-06"
tags: ["luch-gdb-integration-b64a7f", "gdb-research"]
created: "2026-10-29T00:00:00Z"
source: "https://lld.llvm.org/ELF/linker_script.html"
source_domain: "lld.llvm.org"
tier: "ground_truth"
content_type: "docs"
type: "raw"
status: "review"
fetch_provider: "web-tool"
utility_score: 14
---

# LLD linker scripts: NOLOAD и SHF_ALLOC

LLD следует значительной части GNU ld script notation, но документирует исключения и собственные решения. NOLOAD задаёт SHT_NOBITS; COPY, INFO и OVERLAY очищают SHF_ALLOC. Это различает отсутствие байтов в файле и резервирование памяти. Debug sections нельзя считать безопасными только по имени: проверять section flags и program headers, а правило NOLOAD для heap/stack подтверждать конкретным образом.

Поддержка: «NOLOAD: set sh_type to SHT_NOBITS.».

Граница: Documentation identifies itself as 24.0.0git, not pinned LLVM23.1 validation.

R-DEBUG-1: разделы 7, 13; D18.
