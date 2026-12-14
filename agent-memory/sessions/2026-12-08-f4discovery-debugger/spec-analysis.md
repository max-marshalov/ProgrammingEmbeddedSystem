# Spec Analysis

## Explicit Requirements
Язык Luch; плата по ссылке ST; прошивка для проверки debugger; внешний ST-Link; явные пины.

## Inferred Requirements
Нужны ELF+BIN, DWARF, воспроизводимая сборка, наблюдаемые LED и предсказуемые значения в GDB.

## Chosen Defaults
STM32F407VGT6/MB997; HSI 16 МГц; 0,5 с SysTick; `-O0`; WSL Ubuntu 22.04; OpenOCD+GDB.

## Acceptance Criteria
См. R-F4DISCOVERY-DEBUG-1: корректная карта F407, успешная сборка/DWARF/GDB-проверка и полная аппаратная инструкция.

## Out of Scope
Новый compiler target, PLL, ISR/RTOS/UART/SWO, физический PASS без оборудования.
