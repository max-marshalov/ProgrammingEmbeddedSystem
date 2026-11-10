---
title: "ST PM0214: Cortex-M4 reset, MSP, PC и VTOR"
id: hpr-depth-runtime-01
tags: [luch-gdb-integration-b64a7f, gdb-research, locus-session-startup-identity]
created: 2026-10-29T00:00:00Z
source: https://www.st.com/resource/en/programming_manual/pm0214-stm32-cortexm4-mcus-and-mpus-programming-manual-stmicroelectronics.pdf
source_domain: www.st.com
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: web-tool
utility_score: 17
---

# ST PM0214: Cortex-M4 reset, MSP, PC и VTOR

Прочитаны pp.19 и 40 PM0214 Rev10 (March2020): reset загружает MSP из первого слова векторов и PC из второго; Thumb bit должен быть установлен. VTOR позволяет перенести таблицу после reset. Поэтому запись PC загрузчиком не доказывает правильное начальное состояние. Конкретный boot alias и адрес RAM определяются платформой, не этим общим руководством.

Опорный фрагмент: «the processor loads the MSP».

Связь: R-DEBUG-1 разделы3/10/13, D01/D02/D17/D18. Read2026-10-29; модель reset документирована, стенд не проверен. Suggested by [[hpr-runtime-17]]: loader PC contract требует сравнения с аппаратным reset.
