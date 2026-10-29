# Context

## Objective

Measure what an STM32F427VIT6 does on a standalone SDK-1.1M — no cLab
loader, no HAL, no libc — and turn the measurements into the next
runtime profile, decisions and tasks.

The cLab contract (R-RUNTIME-1) covers a RAM image loaded by the
service on an F407. It says nothing about reset, flash boot, the real
clock tree, UART, DWARF or the F427's larger memory map. The board on
the bench is an F427, and the user made it the primary target.

## What the work was

`experiments/sdk11m-probe`, a self-contained C project built with
`clang` → `ld.lld` → `llvm-objcopy`, with its own linker scripts,
OpenOCD config and host tools. Seven probes, one upload each:

- `00_identity` — DEV_ID, flash size, UID, RCC, SRAM1/2/3, CCM;
- `01_clock_ab` — HSI 16 vs HSE 25 → PLL 168, workload, delay, UART;
- `02_trap` — `__luch_trap(20)`, BKPT;
- `03_badaddr` — which addresses actually fault;
- `04_unaligned` — `u32` at `0x20000001`;
- `05_irq_sw` — PC15/EXTI15 → NVIC IRQ40;
- `06_button` — physical PC15, both edges, DWT timestamps, bounce.

The first read-only step dumped the factory 2 MB flash and identity.
The user allowed replacing the factory firmware; option bytes were never
written.

## Repo facts

- `docs/` is human-only. The agent does not write there, not even to fix
  the Type 407/427 mismatch.
- Generated layer: `specs/`, `adrs/`, `agent-memory/`, `research/`,
  `knowledge-base/`, `prompts/`, `tasks/` + `TASKS.md`,
  `experiments/`.
- `docs/hardware.md` still names Type 407 as the target; the connected
  board is Type 427. This was reported, not edited.
- The cLab board is an F407; the standalone board is an F427. They have
  different DEV_IDs, flash banks, SRAM and IRQ lists.

## Board facts

- FTDI `0403:6010`, JTAG; UART is the second interface:
  `/dev/serial/by-id/usb-LMT_Ltd._SDK_1.1M_Debugger-if01-port0`.
- `DBGMCU_IDCODE=0x20016419` → DEV_ID `0x419`, REV_ID `0x2001`.
- Flash 2048 KiB, dual bank; SRAM 192 KiB + 64 KiB CCM.
- Factory image sha256
  `847828ff99d899072a8c0e66bd7b53152edb39003f6ea6a0be0590fb9b60fbc5`,
  backup at `/tmp/opencode/sdk11m-backup/`.
- OpenOCD 0.12.0; stable at 500 kHz, not at 2 or 1 MHz.
- Button PC15 is on the side panel next to the LEDs; active low, with
  an RC network (3 kΩ / 330 Ω / 0.1 µF) that removes bounce.
- Current flash image after the session: `00_identity` (3500 bytes).

## Constraints

- No HAL, no libc, no CubeIDE.
- Comments and docs in Russian (N2).
- The cLab contract must remain valid; the standalone profile is
  additive.
- `docs/` is read-only for the agent.

## Active decisions

- ADR-0004 — standalone configures HSE 25 → PLL 168; cLab inherits the
  loader clock; ADR-0002 survives for cLab.
- ADR-0005 — UART6 115200 plus CCM trace as the standalone console.
- ADR-0006 — F427 primary standalone, F407 cLab/reference.

## Paths

- `experiments/sdk11m-probe/`
- `specs/2026-10-29-standalone-f427.md`
- `knowledge-base/sdk11m-f427-stand.md`
- `adrs/0004-*`, `adrs/0005-*`, `adrs/0006-*`
- `tasks/T-5.md` … `tasks/T-10.md`
