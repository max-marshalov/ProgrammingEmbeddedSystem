# Reasoning

## Why this experiment exists

cLab answered "what does the loader require?" but not "what does the
board do after reset?". The two are different environments:

- cLab leaves HSE 25 MHz running; standalone resets to HSI 16 MHz.
- cLab loads into RAM at `0x2000D000`; standalone boots from flash.
- cLab has a trace service; standalone has UART and a debugger.
- cLab is an F407; the bench board is an F427.

Every one of those differences can invalidate a runtime assumption, so
the experiment measured each rather than inferring it.

## The A/B clock decision

The first temptation was to keep the cLab constant `BOARD_HCLK_HZ=25M`.
It is wrong by 25/16 on standalone, and the error is self-consistent:
delay and baud scale together, so the runtime looks internally correct
while running 1.5625× slow. This is the same class of defect as the
cLab CRC and the print terminator.

A/B made the tradeoff measurable:

- A is simpler and has no PLL failure mode, but leaves 10.5× unused and
  keeps a constant that is only correct in cLab.
- B matches the vendor and cLab frequency, but adds HSE timeout, flash
  wait states and APB prescalers.

B won on evidence: same cycle count, 1.000 s vs 0.095 s, `delay_ms`
error +0.038% over 1 s, UART 512/512, stable across three repeats. The
fallback keeps A as the failure path. 180 MHz was rejected because it
needs overdrive and was not measured.

The important implementation rule: after either path, derive HCLK/APB
from RCC registers. A constant would be wrong exactly when the fallback
fires.

## Why both UART and CCM trace

UART is live and human-readable, but a fault that parks before flushing
loses the tail, and the debugger is not always attached. CCM survives a
park and gives cycle-stamped events, but needs a debugger to read.

Both are needed because the fault path itself changes under a debugger:
with gdb attached, BKPT stops; without it, BKPT escalates to HardFault.
Testing only the attached case would miss the path the runtime is
designed for.

## Bugs that mattered

**USART6 register map.** The first driver used the F1/F7 map (CR1 at
0x00, ISR at 0x1C, TDR at 0x28, UE bit 0). The F4 map is SR 0x00,
DR 0x04, BRR 0x08, CR1 0x0C; UE is bit 13. The symptom was a hang in
`uart_putc` waiting for TXE, not a wrong byte, so it looked like a clock
or pin problem. It was found by checking RM0090's USART chapter against
the header, not by guessing at the baud rate.

**CRC and state ordering.** `trace_finish` computed the CRC while
`state=1`, then wrote `state=2`. The decoder computed over `state=2` and
reported mismatch. The stored CRC was valid for the bytes at the moment
it was computed; the bug was mutating a covered field afterwards. Fix:
set `state=2` first, zero `crc`, then compute. The external decoder is
what caught it — the C code would happily verify its own old state.

**OpenOCD speed.** 2 MHz programmed flash once, then produced
`Invalid ACK (6)` and failed writes; 1 MHz also failed; 500 kHz was
stable. This is a property of this FT2232/board, recorded in the config
rather than hidden in a retry loop.

**Invalid address is not a range check.** Reading `0x80000000`,
`0xFFFFFFF0`, `0x60000000` returned 0; `0xE0100000` returned
`0x20030000`. Only `0x08200000`, just past flash, produced BusFault
(`CFSR=0x8200`, `BFAR=0x08200000`). R17's "invalid address" cannot be
implemented as "any unmapped read faults"; it needs an explicit range
check or MPU. The probe now uses `0x08200000` for the fault test.

## The detached trap path

A plain NRST does not clear `DHCSR.C_DEBUGEN`, so after a reset the
core still stops at BKPT instead of escalating. The workaround is to
halt, write `DHCSR=0xA05F0000` (clear `C_DEBUGEN`/`C_HALT`, resume),
and detach. The measured escalation sets `HFSR.DEBUGEVT=0x80000000`,
not the expected `FORCED=0x40000000`; `CFSR=0`, code remains 20. This
makes the HFSR bit an environment detail, not a contract: R16 is
satisfied by the code in `R0`/`luch_error_code` and the BKPT itself.
A genuine BusFault at `0x08200000` stays `FAULT BUSFAULT code=0`, so
the discriminator works in both directions.

## The button is already debounced

The schematic has R11 = 3 kΩ pull-up, R12 = 330 Ω series and C7 =
0.1 µF. With the switch closed the time constant is about 30 µs; open
it is about 333 µs. The EXTI ISR sees clean edges: four presses (three
short, one 2.823 s hold) produced exactly eight edges, no bounce. A
software debounce is therefore not required on this board, but 10–20 ms
is the portable default for boards without the RC network. The ISR
records only `DWT_CYCCNT` and the pin level; printing stays in the main
path.

## What was deliberately not done

- No option-byte writes or RDP changes.
- No 180 MHz/overdrive.
- No F407 standalone linker; F407 stays the cLab reference.
- No `print` signature decision; that belongs to the spec owner.
- No edits under `docs/`, despite the Type 407/427 mismatch.
