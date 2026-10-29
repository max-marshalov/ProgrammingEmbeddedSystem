# Summary

## Outcome

The standalone F427 profile is measured and landed. The board boots from
flash at 168 MHz, prints over USART6, records a CRC-checked CCM trace,
supports DWARF debugging and distinguishes language traps from hardware
faults — all without cLab, HAL or libc.

**Landed**

- `experiments/sdk11m-probe/` — six probes, startup, clock A/B, UART6,
  trace, faults, linker scripts, OpenOCD config, host tools, README and
  HYPOTHESES.
- `specs/2026-10-29-standalone-f427.md` (R-RUNTIME-2) plus index row.
- `knowledge-base/sdk11m-f427-stand.md` plus index row; corrected the
  old cLab CRC table (per-byte XOR, no final XOR).
- `adrs/0004..0006` plus index; ADR-0002 marked superseded for `flash`
  only.
- `tasks/T-5..T-10`; T-2 marked done for the clang pipeline, compiler
  half moved to T-8.
- `agent-memory/sessions/2026-10-29-standalone-f427/` — this session.

**Untouched:** `docs/`, including `docs/hardware.md` (user's edit) and
the vendor submodule.

## Key numbers

| Fact | Value |
|---|---|
| DEV_ID / flash | `0x419` / 2048 KiB dual bank |
| Reset clock | HSI 16 MHz, PLL off, `CFGR=0` |
| B clock | 168 MHz, APB1 42, APB2 84, `FLASH_ACR=0x705` |
| Workload | 16,000,018 cycles at A; 16,000,066 at B |
| Wall time | 1.000 s at A; 0.095 s at B (≈10.5×) |
| delay_ms(1000) | +0.41% at A; +0.038% at B |
| UART | 512/512 bytes at both clocks |
| Flash image | 3500 bytes, boots at `0x08000000` |
| Bank 2 | 256-byte pattern at `0x08100000`, verify OK |
| Trap with gdb | stops at BKPT, `R0=0x14`, `LANG_ERROR code=20` |
| Bad address | `0x08200000` → BusFault `CFSR=0x8200`, `BFAR=0x08200000` |
| Unaligned | `0x20000001` → UsageFault `CFSR=0x01000000` |
| IRQ | EXTI15 → IRQ40, count 1 |

## What changed in the model

1. **Standalone does not inherit the cLab clock.** The 25 MHz constant
   is wrong by 1.5625 after reset. ADR-0004 configures 168 MHz with an
   HSI fallback and derives all constants from RCC.
2. **F427 is not "F407 with more memory".** It has dual-bank 2 MB
   flash, SRAM3, a different DEV_ID and a different IRQ list. ADR-0006
   keeps two explicit targets.
3. **"Invalid address" is not a synonym for BusFault.** Several
   unmapped reads return 0; only `0x08200000` faulted. R17 needs a
   range check/MPU, and the test address is now fixed.
4. **The debugger changes the trap path.** BKPT stops under gdb but
   escalates without it; the standalone error test must run detached.
   OpenOCD `reset run; exit` is not enough: `C_DEBUGEN` remains and the
   core stays halted at BKPT with `HFSR=0`; a physical reset is needed.
5. **The F4 USART map is not the F1/F7 map.** The first driver hung on
   TXE because of it.

## Lessons

- A checksum computed before a covered field changes is a self-
  consistent error; the external decoder caught it.
- Prefer a value produced outside the system under test. The decoder's
  CRC selftest and the register readings are that kind of check.
- Slow the adapter down before suspecting the target: 500 kHz was
  stable where 2 MHz produced `Invalid ACK`.
- If flash is erased/lockup, recover at 100 kHz with
  `connect_assert_srst` to program, then reconnect without it to
  release SRST; otherwise gdb reads flash as zero while reset is held.
- Do not generalise "outside the map" from one faulting address to all
  of them.

## Open items

- T-9: BKPT without a debugger (`HFSR.FORCED`).
- T-10: physical button and debounce.
- T-5/T-6: promote the runtime and split F427/F407 linker+IRQ.
- T-7: `print` ABI.
- T-8: DWARF for compiler-emitted images.
- 180 MHz, second-bank code, RDP decoding.
