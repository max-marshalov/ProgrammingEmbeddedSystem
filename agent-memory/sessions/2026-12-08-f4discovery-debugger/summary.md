# Summary

## Status
done

## Work Completed
Создан `examples/f4discovery-debugger/`: Luch main, F407 runtime, LLVM build, OpenOCD/GDB scripts, QEMU verification и русская инструкция. На физической F407 сохранён backup, образ записан/verified; OpenOCD+GDB и free-run проверки пройдены. R-F4DISCOVERY-DEBUG-1 и [[stm32f4discovery-external-swd-debugging]] обновлены.

## Current State
BIN 1140 байт, SP `0x20020000`, RESET `0x08000391`, DWARF `No errors`. QEMU PASS. Hardware PASS: flash sections matched, breakpoints/step/next/finish/backtrace/locals/static; SysTick `debug_ticks 1→2`, ODR `0x1000→0x2000`, free-run ODR меняется. `session.gdb` проверен на плате. Backup SHA-256 `24fed1c867af676fc0f0462a34ebb332f18ca20336d33d458940c18c11f73d0e`.

## Remaining Follow-Ups
Визуальное наблюдение LED пользователем не записано; регистры и free-run подтверждены. ST-LINK GDB server несовместим с текущим Under Reset на этой плате; использовать OpenOCD. Общий F407 compiler profile не добавлялся. Протокол: `research/evidence/2026-12-08-f4discovery-hardware.md`.
