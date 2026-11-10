---
title: "RM0090 Rev17: F407 boot alias и MEMRMP"
id: hpr-gap-runtime-01
tags: [luch-gdb-integration-b64a7f, gdb-research, gap-fetch]
created: 2026-11-10T00:00:00Z
source: https://www.st.com/resource/en/reference_manual/dm00031020-stm32f405415-stm32f407417-stm32f427437-and-stm32f429439-advanced-armbased-32bit-mcus-stmicroelectronics.pdf
source_domain: st.com
tier: ground_truth
content_type: docs
type: raw
status: review
fetch_provider: local-pdf-pypdf-pymupdf
utility_score: 18
---

# RM0090 Rev17: F407 boot alias и MEMRMP

Точная прочитанная редакция сохранена без изменений: [RM0090-Rev17.pdf](../inputs/gdb/source-evidence/RM0090-Rev17.pdf), [манифест SHA-256](../inputs/gdb/source-evidence/manifest.json). Это тот же ранее полученный LFS-объект, не новый источник и не изменённый документ.

Локальный PDF **RM0090 Rev17, June2018**, 1747 страниц, 21928652 байта; SHA256 `6b0e1d3bd9dfd0af230f65195652909dda687d784facae3f5f3d592e2c130495`. Прочитан 2026-11-10 из LFS object `.git/lfs/objects/6b/0e/6b0e1d3bd9dfd0af230f65195652909dda687d784facae3f5f3d592e2c130495`; текст читается pypdf, таблица boot и поля MEM_MODE проверены по изображениям страниц69/290. Онлайн-ссылка обозначает семейство документа и может отдавать другую редакцию; эта карточка относится только к локальному Rev17.

§2.4, pp69–70: boot alias выбирается BOOT0/BOOT1; CPU берёт исходный стек из0x00000000 и reset entry из0x00000004. При SRAM boot application должна перенести vector table. §§9.2/9.2.1, pp289–290 относятся именно к STM32F405xx/07xx и415xx/17xx: MEM_MODE00=Flash,01=system Flash,10=FSMC bank1,11=SRAM1 по адресу0; software remap может обойти BOOT pins. Это отличается от простого присваивания PC и не определяет автоматически loader-сценарий cLab.

Связь: CG-03; R-DEBUG-1 §§3,10,13; D01,D16,D17. Чтение документа не подтверждает текущее состояние BOOT/MEMRMP/VTOR реального стенда.
