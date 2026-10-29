# ADR-0005: Use UART6 and a CCM trace buffer as the standalone console

**Status**: Accepted
**Date**: 2026-10-29

## Context

cLab supplies a trace service: an image writes events into CCM at
`0x10000000`, the loader reads them and draws the Event chart and
Terminal. On a standalone SDK-1.1M there is no loader and no service.
The runtime still needs a way to report boot state, test results, a
language error and a post-mortem after a fault.

The board's on-board FT2232 exposes two interfaces: JTAG and a virtual
COM. The COM is wired to USART6 on PC6/PC7 (AF8), 115200 8N1. It is the
only console that works without a debugger, which matters because the
debugger changes BKPT behaviour and therefore changes the fault path
being tested.

Two transports were measured:

* USART6, polled, no HAL: 512/512 bytes received intact at both 16 and
  168 MHz.
* CCM buffer at `0x10000000`, read through OpenOCD/gdb after the target
  parks: binary header plus 16-byte entries, CRC-checked, 2048 entries.

## Considered Options

* **UART6 only** — simple, visible live, but a fault that hangs before
  flushing loses the last lines, and there is no structured record.
* **CCM trace only** — structured and survives a hang, but requires a
  debugger to read and gives no live output.
* **UART6 plus CCM trace** — live text for humans, structured
  post-mortem for analysis, and the same event model as cLab.
* **Semihosting or SWO** — semihosting requires a debugger; SWO is not
  wired to the FT2232 on this board.
* **USART1 on PA9/PA10** — possible, but the vendor manual discourages it
  and it is not the debug connector's COM.

## Decision

The standalone profile uses both:

* **USART6 at 115200 8N1** as the live console and as the place where a
  language error prints `LANG_ERROR code=<n>` before the trap.
* **A CCM trace buffer at `0x10000000`** with a 32-byte header
  (`magic`, `count`, `capacity`, `crc`, `state`, reserved) and 16-byte
  entries (`cycles`, `tag`, `a`, `b`), capacity 2048. `state=2` is set
  before the CRC is computed. The CRC is cLab's non-standard variant:
  XOR `0xFFFFFFFF` after every byte, no final XOR.

The UART driver is polled and HAL-free, like the rest of the runtime.
The CCM buffer is not a cLab protocol implementation; it is a local
post-mortem format with the same event idea, read by
`host/decode_trace.py`.

OpenOCD runs at 500 kHz on this FT2232. 2 MHz and 1 MHz produced
`Invalid ACK (6) in DAP response` and failed writes; 500/250/100 kHz
worked. The slower adapter is part of the documented setup, not a
workaround hidden in a script.

## Consequences

**Positive:**

* A failing standalone image can explain itself without cLab.
* The live UART line is readable by a human and by a host script; the
  CCM buffer survives a park and gives cycle-stamped events.
* The fault path can be tested with the debugger detached, because the
  UART does not need it.
* The event model maps cleanly onto cLab's Event chart, so the runtime
  can share one `trace_event` idea across profiles.

**Negative:**

* Two transports to keep working; UART6 pins and the virtual COM are
  board-specific.
* The CCM format is local and not interchangeable with the cLab trace
  without a converter.
* Polled UART blocks while transmitting; acceptable at 115200 for
  diagnostics, not a general I/O layer.

**Neutral:**

* The trace buffer is 32 KB of the 64 KB CCM, leaving the rest for
  post-mortem data; capacity can be reduced if CCM pressure appears.

## Alternatives Rejected

### UART6 only

The original probes printed to UART and nothing else. A fault that parks
before the last flush loses the tail, and there is no cycle-stamped
record to correlate with a workload. Rejected as the only channel.

### CCM trace only

Reading it needs a debugger, and the debugger intercepts BKPT, which is
exactly the event the standalone fault test needs to observe without
interference. Rejected as the only channel.

### Semihosting

It requires a debugger connection and is not available in a standalone
run; it would make the console unavailable in the configuration that
matters most.

## Related

* Supersedes: —
* Superseded by: —
* Related ADRs: ADR-0003 (terminate the trace on every path), ADR-0004
  (clock), ADR-0006 (target).
* Evidence: `experiments/sdk11m-probe/HYPOTHESES.md` HW5, HW7, HW11;
  `specs/2026-10-29-standalone-f427.md`.
