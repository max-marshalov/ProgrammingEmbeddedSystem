# Architecture Decision Records

This directory contains the architectural decision log for the project.
Each ADR documents one significant architectural decision, its context, and its consequences.

## Index

| ID | Title | Status | Date |
|---|---|---|---|
| [ADR-0001](0001-build-the-runtime-without-hal-and-libc.md) | Build the runtime without HAL and libc | Accepted | 2026-10-12 |
| [ADR-0002](0002-take-the-clock-tree-from-the-loader.md) | Take the clock tree from the loader and do not reconfigure it | Accepted for cLab; superseded for flash by ADR-0004 | 2026-10-12 |
| [ADR-0003](0003-terminate-the-trace-on-every-path.md) | Terminate the trace on every path, including fault handlers | Accepted | 2026-10-12 |
| [ADR-0004](0004-configure-the-standalone-clock.md) | Configure the standalone clock, inherit it in cLab | Accepted | 2026-10-29 |
| [ADR-0005](0005-use-uart6-and-ccm-trace-on-standalone.md) | Use UART6 and a CCM trace buffer as the standalone console | Accepted | 2026-10-29 |
| [ADR-0006](0006-make-f427-the-primary-standalone-target.md) | Make the F427 the primary standalone target, keep the F407 as cLab reference | Accepted | 2026-10-29 |

ADR-0001 to ADR-0003 concern the compiler runtime and its interaction
with the ITMO CLAB stand; they were decided together after the contract
of the loading service was measured rather than read off the vendor SDK:
see [R-RUNTIME-1](../specs/2026-10-12-clab-contract.md). ADR-0004 to
ADR-0006 extend the same runtime to the standalone SDK-1.1M with the
F427; see [R-RUNTIME-2](../specs/2026-10-29-standalone-f427.md).

## How to add a new ADR

1. Copy the template from `skills/adr-audit/SKILL.md`.
2. Name the file `NNNN-short-imperative-title.md` using the next sequential number.
3. Fill in all sections.
4. Add the entry to the index table above.
5. Commit with message: `docs(adr): add ADR-NNNN <title>`