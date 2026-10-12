# Summary

## Outcome

The contract of the ITMO CLAB loading service is established and landed
in the repository. The cause of the images that hung the loader is
found, fixed, and confirmed on the stand.

**Landed**

- `experiments/clab-probe/` — 32 files, the working prototype: three
  link profiles, startup and fault handlers, trace port, checksum, eight
  probes, Makefile, three tools. Builds and passes its full run in its
  new location with no adjustment.
- `specs/2026-10-12-clab-contract.md` (R-RUNTIME-1) plus its index row.
- `knowledge-base/` — created. `itmo-clab-contract.md` holds the verified
  facts, each with a source and how it was checked; `README.md` is the
  index.
- `adrs/` — created. ADR-0001 freestanding runtime, ADR-0002 clock tree
  from the loader, ADR-0003 termination on every path, plus the index.
- `agent-memory/sessions/2026-10-12-clab-contract/` — this session.
- `tasks/` + `TASKS.md` — created. Four tasks for the next phase.
- `AGENTS.md` and `README.md` — `experiments/` declared.

**Untouched:** everything under `docs/`, including the vendor submodule.

## The three defects

All three had the same shape, which is the actual finding of this
session: **each was a self-consistent error, and each passed its own
check.**

| Defect | How it hid | How it was caught |
|---|---|---|
| Polynomial `0xEDB8832` — one digit short of `0xEDB88320` | the expected value was computed by the same function that produced the actual one | running the vendor reference and comparing its checksum over the same block: `0xF6D0F4D9` vs `0xE816A333` |
| `print_u32` wrote its terminator *before* the digits | the digits were right; `strlen` then walked into uninitialised stack, and `tracelog_size` was unaffected so the checksum still matched | the stand's Terminal showed garbage after every number |
| Clock assumed 16 MHz | the divisor and the SysTick period were scaled together, so the runtime was consistent with itself | bounding from below against the service's own time limit: 195 000 000 DWT cycles completed, so ≥ 24.4 MHz, and only 25 MHz fits |

A fourth, structural: `LDFLAGS :=` in the Makefile expanded before the
profile-specific variable took effect, so `make flash` silently produced
a `clab` image. It was caught because the target existed and produced an
artifact that did not match.

## What is now known about the service

Stated in full in `knowledge-base/itmo-clab-contract.md`. The three
results that shaped decisions:

1. **The checksum is not a standard CRC-32.** Reflected polynomial
   `0xEDB88320`, per-byte XOR, over `sizeof(traceinfo_t) +
   tracelog_size`. Control value for `"123456789"`: `0x10727FA2`, where
   `zlib` gives `0xCBF43926`. Getting this wrong hangs the loader
   silently.
2. **A program that does not finish gets no trace at all** —
   `LoaderGeneric.waitInfo() Timeout`. The service cannot distinguish a
   wrong checksum from a missing completion signal.
3. **`BKPT` is not fatal; failing to finish is.** A probe that traps,
   records the cause, then computes the checksum and resets works on the
   stand. `HFSR.FORCED` (`0x40000000`) is what separates a trap from an
   invalid access.

## Measured

- `HCLK = 25 MHz` — the loader leaves the board on HSE 25 MHz, AHB
  undivided.
- Trace capacity: 2557 records.
- Image used: about 1.7 KB of a 76 KB window.
- QEMU models CCM, SRAM, SysTick and NVIC; it does not model DWT, GPIO
  or RCC.

## Current state

Fourteen hypotheses, none open: nine confirmed on the stand, one removed
by the user, one measured and applied, one reclassified with a
diagnosis, three closed by the fact of success.

The four tasks in `tasks/` are the next phase. Nothing is in flight.