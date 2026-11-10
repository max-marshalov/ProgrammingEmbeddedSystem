---
title: "LLVM release process: main не равен stable"
id: "hpr-arm-19"
tags: ["luch-gdb-integration-b64a7f", "gdb-research"]
created: "2026-10-29T00:00:00Z"
source: "https://llvm.org/docs/HowToReleaseLLVM.html"
source_domain: "llvm.org"
tier: "ground_truth"
content_type: "docs"
type: "raw"
status: "review"
fetch_provider: "web-tool"
utility_score: 14
---

# LLVM release process: main не равен stable

LLVM выпускает major releases примерно раз в шесть месяцев, создаёт release branches и подписанные final tags; main переключается на следующий development version. Это объясняет, почему документация 24.0.0git и прочитанный main source не доказывают поведение LLVM23.1. Для G0 нужны конкретный release tag, точные бинарные версии, package provenance и повторяемые минимальные проверки на целевой архитектуре.

Поддержка: «LLVM is released on a time-based schedule».

Граница: Release procedure is a process description, not a guarantee of this target regression status.

R-DEBUG-1: разделы 3, 7; D18.
