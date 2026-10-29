# ADR-0006: Make the F427 the primary standalone target and keep the F407 as the cLab reference

**Status**: Accepted
**Date**: 2026-10-29

## Context

The project documentation names the Type 407 (STM32F407VGT6) as the
target and describes the Type 427 (STM32F427VIT6) as another module.
The cLab stand is an F407. The board now connected for real-hardware
work is an F427, and the user has made it the primary target.

The two parts are not interchangeable:

| | F407 | F427 |
|---|---|---|
| DEV_ID | 0x413 | 0x419 |
| Flash | 1 MB, single bank | 2 MB, dual bank |
| SRAM | 128 KB (SRAM1+2) | 192 KB (SRAM1+2+3) |
| CCM | 64 KB | 64 KB |
| Max clock | 168 MHz | 180 MHz |
| External IRQs | 82 | 82, but the vector list differs in places |

The 2 MB flash is two 1 MB banks at `0x08000000` and `0x08100000`, with
separate sector maps. OpenOCD reports `Dual Bank 2048 kiB` and
programmed a 256-byte pattern at `0x08100000` with `verify` OK. A single
`FLASH 2048K` region works for the linker at the address level, but code
placement across the bank boundary and the second bank's sector erase
are not yet characterised.

The experiment measured the F427: HSI 16 MHz after reset, HSE 25 →
PLL 168 MHz, 192 KB SRAM plus CCM, 82 external vectors, UART6, DWARF,
EXTI15 and the fault paths.

## Considered Options

* **Retarget everything to the F427** — matches the connected board, but
  discards the cLab F407 contract and the documentation's reference.
* **Keep the F407 as the only target** — matches the docs and cLab, but
  does not describe the hardware in hand and leaves 1 MB flash and 64 KB
  SRAM unused.
* **Two explicit targets: F427 primary standalone, F407 cLab/reference**
  — one runtime core, per-target linker scripts, IRQ tables and memory
  constants.
* **One "F4 superset" target** — smaller file count, but hides real
  differences (SRAM3, dual bank, IRQ list) behind `#ifdef`s and makes a
  wrong memory map compile silently.

## Decision

The F427 is the primary standalone target. The F407 remains the cLab
target and the documentation reference. The runtime keeps one core and
two explicit target descriptions:

* `flash427.ld`: 2 MB flash at `0x08000000`, 192 KB RAM at `0x20000000`,
  64 KB CCM, stack at `0x20030000`.
* a future `flash407.ld`: 1 MB flash, 128 KB RAM, same CCM.
* per-target `Irq` enums and vector tables; the F427 table is 16 system
  vectors plus IRQ0..IRQ81, with `EXTI15_10` at IRQ40.

`docs/` is not edited by the agent. The mismatch between the docs
(Type 407 as target) and the connected board (F427) is reported in the
spec and in chat; the human owner decides whether the docs change.

## Consequences

**Positive:**

* The experiments describe the board that is actually on the bench.
* The cLab contract and its F407 measurements remain valid.
* Per-target linker and IRQ files make a wrong memory map a build-time
  error rather than a silent runtime fault.
* The F427's extra SRAM3 and second flash bank are available where they
  are proven.

**Negative:**

* Two target descriptions and two linker scripts to maintain, and the
  F407 standalone path is not yet built or tested.
* The docs still say Type 407; until the human owner updates them, the
  spec is the authoritative record for the F427.
* The F427's second bank and 180 MHz remain only partially
  characterised.

**Neutral:**

* The cLab board is an F407, so cLab experiments continue to exercise
  the F407 description; standalone experiments exercise the F427 one.

## Alternatives Rejected

### Retarget everything to the F427

The cLab stand is physically an F407. Declaring the F427 the only target
would make the cLab profile describe hardware it does not run on, and
would invalidate the measured 1 MB/128 KB contract.

### Keep only the F407

It contradicts the connected board and the user's decision, and it
throws away the 2 MB flash and SRAM3 that the F427 actually has.

### One F4 superset target

The differences are not cosmetic: `SRAM3` at `0x20020000` does not exist
on the F407, and the second flash bank has its own sector map. A
superset would either reserve memory that is not there or hide the
choice in preprocessor branches. Explicit targets are cheaper to audit.

## Related

* Supersedes: —
* Superseded by: —
* Related ADRs: ADR-0004 (clock), ADR-0005 (console).
* Evidence: `experiments/sdk11m-probe/HYPOTHESES.md` HW1, HW6-HW8;
  `specs/2026-10-29-standalone-f427.md`.
