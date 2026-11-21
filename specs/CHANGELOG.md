# Spec changelog (frozen)

Historical entries moved from `specs/spec.md` on 2026-11-22. New changes are
recorded in a `## Changelog` section of the changed spec.

- 2026-11-16: уточнены шаблон и двуязычные поля заголовка расширений; правило `compiler/` сужено до новых предложений и контрактов, существующий README остаётся руководством; добавлено явное «запрос не равен одобрению».
- 2026-11-16: уточнено владение статусами расширений: решение принимает пользователь, агент только фиксирует `approved`/`rejected`/`migrated` после записанного решения; это согласовано с процессом в `spec-workflow`.
- 2026-11-16: предложения `compiler/FLOAT.md` и `compiler/ATOMIC.md` перенесены в `specs/extensions/` как EXT-FLOAT-1 и EXT-ATOMIC-1; реализации остались в R-FLOAT-1 и R-ATOMIC-1, изменение статуса требует явного review пользователя.
- 2026-11-16: created R-EXTENSIONS-1 — a separate `specs/extensions/` proposal layer with `EXT-*` IDs, statuses `proposed | approved | rejected | migrated`, and an explicit user-review gate; the process lives in the `spec-workflow` skill, not in `AGENTS.md`.
- 2026-11-16: created retrospective R-FOR-1, R-CONST-1, R-SWITCH-1, R-ARRAY-1, R-STRUCT-1, R-SIZEOF-1, R-REF-1, R-ADDR-1 and R-MODULE-1 for the contracts already implemented in PR #1.
- 2026-11-12: R-SDK-TETRIS-1 дополнен повёрнутым полем 120×60, случайными семёрками фигур, счётом, временным антидребезгом и проверкой flash.
- 2026-11-12: created R-COMPILER-APP-1 — app-image компилятора для Windows и WSL, runtime lookup и проверка запуска.
- 2026-11-12: updated R-CONTROL-EXAMPLES-1 — 8 программ QEMU, исправление ожидания HardFault, полный verify 264/0/0 и self-review.
- 2026-11-12: created R-CONTROL-EXAMPLES-1 — самостоятельные программы QEMU и повторный аудит шести builtins.
- 2026-11-12: updated R-CONTROL-BUILTINS-1 и R-LANG-ROADMAP-1 — L1–L4 реализованы, полный verify 256/0/0; физическая приёмка отдельно.
- 2026-11-12: created R-CONTROL-BUILTINS-1 — шесть builtins, terminator-flow и эффекты разрешения IRQ из critical.
- 2026-11-12: created R-LANG-ROADMAP-1 — пробелы строк/builtins/IRQ, вопросы контракта, граф реализации и критерии приёмки.
- 2026-11-10: записано отдельное неутверждённое предложение inline-ассемблера; реализация в язык не добавлена.
- 2026-11-10: создана R-HW-DMA-1 для USART6 DMA и изолированной SRAM-области.
- 2026-11-10: создана R-UART-IRQ-1 для проверки USART6 loopback через ISR.
- 2026-11-10: создана R-HW-IRQ-1 для отдельных тестов TIM6 и EXTI на физическом стенде.
- 2026-11-10: создана R-ATOMIC-1 для seq_cst atomic_u32 и проверки ISR/main.
- 2026-11-10: создана R-ISR-1 для обработчиков с реальным импортом enum Irq и сквозными проверками ABI.
- 2026-11-10: создана R-SPI-TEST-1 для неразрушающего теста SPI1/W25Q128JV.
- 2026-11-10: расширена R-FIRMWARE-1 слабым переопределением допустимых векторов и независимой проверкой механизма exception return.
- 2026-11-10: создана R-FLOAT-1 по уточнению пользователя — IEEE binary32, без double; исходный документ языка не изменяется.
- 2026-11-10: исправление R-FIRMWARE-1 — разделение таблиц IRQ F427/F405 и проверка границ после выявления неполной таблицы F427.
- 2026-11-10: создана R-CRITICAL-1 для кодогенерации и проверки вложенных critical с восстановлением PRIMASK.
- 2026-11-10: создана R-STATIC-1 для инициализации и жизни скалярных static и проверок .data/.bss.
- 2026-11-10: создана R-TEST-1 для многоуровневых тестов compiler/ARM/QEMU и аппаратных примеров с матрицей ограничений языка.
- 2026-11-10: создана R-PERIPHERAL-1 для встроенных volatile-операций, `@dmb` и примера LED1 с проверкой ARM/QEMU.
- 2026-11-10: создана R-FIRMWARE-1 для сборки ELF/BIN и минимальных профилей flash и qemu с отдельной аппаратной проверкой; зафиксирована 32-битная цель ARM Cortex-M4.
- 2026-11-10: расширена R-LANG-BASE-1 планом связи ANTLR, AST, статического анализа и проверяемого скалярного LLVM-среза.
- 2026-11-10: создана R-LANG-BASE-1 для скалярных типов, семантического ядра и поэтапной архитектуры компилятора.
- 2026-09-18: created R-SKILLS.
- 2026-09-18: created R-SKILLS-2 for prompt archival, Kotlin, compiler, and Graphviz skills.
- 2026-09-18: extended R-SKILLS-2 with researched ANTLR4 compiler guidance.
- 2026-10-05: created R-SKILLS-3 to remove the UI/UX skills (no UI in the requirements).
- 2026-10-07: created R-SKILLS-4 to drop vendor `hyperresearch`, `graphviz-tools`, and `context-management`; retain `adr-audit` and demote `knowledge-graph` to infrastructure.
- 2026-10-12: created R-RUNTIME-1 to land `experiments/clab-probe`, the verified ITMO CLAB contract, and ADRs 0001-0003. Introduces `experiments/` as a generated-layer folder and declares `adrs/`, `knowledge-base/`, `tasks/` and `TASKS.md` for the first time.
- 2026-10-16: dropped pointwise requirement-clause references from specs; the language specification is not yet stable, so a clause number is a moving target.
- 2026-10-29: created R-RUNTIME-2 for the real SDK-1.1M F427: identity, memory, HSI/PLL A/B, flash boot, UART6, CCM trace, DWARF, faults and EXTI. Added ADR-0004..0006 and the `sdk11m-f427-stand` knowledge card. Closed the no-debugger BKPT path (`HFSR.DEBUGEVT`, not `FORCED`) and the physical PC15 button/debounce checks.
- 2026-10-30: extended R-RUNTIME-2 with the I2C1 topology and SSD1306 bring-up: seven ACK addresses, OLED reset through PCA9538 P0, 94 ms frame at 100 kHz and 23 ms at 400 kHz, five clean 400 kHz frames.
- 2026-10-30: added the minimal flash image `09_flash_info` (6428 bytes): it boots from `0x08000000`, initializes the OLED and shows build/reset information; one cold-boot `program ... verify` and the sha256 readback matched.
- 2026-10-30: extended R-RUNTIME-2 with the `@critical` hardware model: PRIMASK nesting/exits, EXTI latency and collapsing, SysTick tick loss, `delay_ms`/DWT behaviour, UART overrun under long masks, and BusFault/UsageFault escalation to HardFault; compiler codegen remains T-14.
- 2026-10-30: closed the I2C1 device map: LSM9DS1 AG/mag at `0x6A`/`0x1C`, MCP79411 RTCC/EEPROM at `0x6F`/`0x57`; keypad 4×3 through PCA9538 `0x71`, RTC start/read, IMU identity/configuration, and a 20-cycle OLED+keypad bus mix with zero errors. The LSM9DS1 accelerometer reports an unphysical ~4 g constant vector; recorded as an open hardware item.
- 2026-10-30: T-15 characterized the remaining I2C1 details: the keypad scan must drive one selected row low and leave the other rows high-Z (the all-output variant masked a third key); cross-row triples `0+4+8`, `2+6+9`, `3+7+11` read without phantom bits. RTC drift over 120 s is ~+205 ppm (~110 ppm standard error), alarm 0/SRAM/EEPROM pass, and VBAT is absent. Tilt tests show LSM9DS1 X/Y saturated at full scale while Z/gyro/mag respond; the accel needs a known-good reference or replacement (T-16).
- 2026-11-12: created R-EXAMPLES-1 for executable Luch examples, PR verification and QMP shutdown compatibility.
- 2026-11-12: created R-QEMU-EXAMPLES-1 for per-example QEMU execution and hardware limitations.
