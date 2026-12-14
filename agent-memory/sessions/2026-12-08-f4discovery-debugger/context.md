# Context

## Task
Создать тестовую Luch-прошивку STM32F4Discovery для проверки GDB через внешний ST-Link и дать точную распиновку.

## Repo Facts
- Общий `flash` — F427, 2 МБ/192 КБ, обязательный SP `0x20030000`.
- F407VGT6 требует 1 МБ flash, 128 КБ основной SRAM, SP `0x20020000`.
- LLVM 23.1.6, QEMU, GDB и OpenOCD доступны в WSL `Ubuntu-22.04`.
- Spec: R-F4DISCOVERY-DEBUG-1 (`specs/2026-12-08-f4discovery-debugger.md`).

## Constraints
`docs/` не изменять. Физической платы у агента нет; аппаратный запуск не заявлять. Новые зависимости не добавлять.

## Active Decisions
Самостоятельный `examples/f4discovery-debugger/`, локальный runtime и прямая LLVM-сборка отладочного IR. LED PD12–PD15, SysTick/HSI. Внешний probe на P1/P2, CN3 OFF, CN2 не использовать.

## Relevant Paths
[[2026-12-07-luch-debugger]], `compiler/runtime/`, `compiler/src/test/resources/debugger/`, `examples/f4discovery-debugger/`.
