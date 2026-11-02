# Summary

## Outcome

The hardware semantics of `@critical` are verified on the F427 at
168 MHz with RAM probes 10-15. The compiler codegen contract is not
yet verified; it is tracked as T-14.

## Key numbers

| Test | Result |
|---|---|
| Nested PRIMASK | `0→1→1→1→0` |
| Exit paths | all restore, final 0 |
| EXTI base latency | 62 cycles |
| EXTI under 1 ms mask | 168204 cycles |
| SysTick 100 ms baseline | 100 ticks |
| SysTick 23/94 ms mask | 78 / 7 ticks |
| `delay_ms(50)` under mask | 8400794 cycles, still works |
| UART 1 ms mask | 500/500 bytes |
| UART 200 ms mask | 1/500, ORE set |
| BusFault under mask | HardFault, `FORCED`, CFSR `0x8200` |
| Unaligned under mask | HardFault, `FORCED`, CFSR `0x01000000` |
| Trap under mask | R0=20, PRIMASK=1, code 20 |

## Landed

- `include/critical.h`
- `src/probes/10_critical_state.c` ... `15c_critical_trap.c`
- `include/uart6.h`, `src/uart6.c` RX API
- `host/uart_flood.py`, `host/run_ram_uart.sh`
- `HYPOTHESES.md` HW19-HW24, `README.md`, knowledge card,
  R-RUNTIME-2, `specs/spec.md`, `TASKS.md`, `tasks/T-14.md`
- prompt archive m02141

## Open items

- T-14: compiler codegen, effects, barriers, non-volatile static.
- Power-cycle the DBG USB and confirm the flashed `09_flash_info`
  display after the I2C timeout.
- T-12 keypad/RTC/IMU; T-13 flash repeatability; print/str ABI.
