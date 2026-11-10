---
title: "Kaleidoscope chapter 9 — Adding Debug Information"
id: hpr-llvm-06
tags: [luch-gdb-integration-b64a7f, gdb-research]
created: 2026-10-29T00:00:00Z
source: https://llvm.org/docs/tutorial/MyFirstLanguageFrontend/LangImpl09.html
source_domain: llvm.org
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 14
read_status: relevant-sections-read
---

# Kaleidoscope chapter 9 — Adding Debug Information

Tutorial показывает добавление source debugging к существующему frontend, DIBuilder, function scope, параметрам и alloca-backed значениям. Prologue получает отдельную политику location, чтобы source breakpoint попадал к пользовательскому коду. Пример намеренно избегает оптимизаций и использует свою семантику типов. Его нельзя копировать как реализацию всех типов «луча» или как доказанную конфигурацию ARM.

Короткая опорная цитата: «we’re going to avoid optimization».

Связь: R-DEBUG-1 §§4, 8; D04, D11, D14.

Метод: relevant sections открыты через web tool; карточка не является полной копией страницы. Доступ проверен 2026-10-29.
