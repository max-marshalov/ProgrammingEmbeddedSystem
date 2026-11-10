# Specs

- [R-SKILLS: Repair project skill installation](2026-09-18-repair-skills.md)
- [R-SKILLS-2: Add researched project skills](2026-09-18-researched-skills.md)
- [R-SKILLS-3: Drop UI/UX skills](2026-10-05-drop-ui-skills.md)
- [R-SKILLS-4: Prune skills with no intent in this repo](2026-10-07-prune-skills.md)
- [R-RUNTIME-1: Fix the ITMO CLAB contract and land the runtime prototype](2026-10-12-clab-contract.md)
- [R-RUNTIME-2: Verify the standalone `flash` profile on SDK-1.1M (F427)](2026-10-29-standalone-f427.md)
- [R-LANG-BASE-1: Начальный слой языка](2026-11-10-language-base.md)
- [R-FIRMWARE-1: Прошивка из скалярного подмножества](2026-11-10-compiler-firmware.md)
- [R-PERIPHERAL-1: Минимальный доступ к периферии STM32F427](2026-11-10-stm32-peripheral.md)

## Changelog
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
