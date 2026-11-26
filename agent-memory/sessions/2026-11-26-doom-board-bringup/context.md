# Context

- Session: `2026-11-26-doom-board-bringup`
- Date: 2026-11-26
- Branch: `test/doom-board-bringup`
- HEAD: `b2f6f4a1bf25ce4c59cddc33d28d137a1de2e2ba`
- Spec: R-DOOM-1 — [[specs/2026-11-25-doom-port]]
- Task: [[tasks/T-13]]
- Prior session: [[2026-11-26-doom-board-readiness]]

## Objective

Execute the hardware bring-up plan on the connected SDK 1.1M board. Every
board action requires an `ask` request with the task and expected/observed
results. Use `todo`; document important evidence and create atomic commits.

## Constraints

- No option-byte writes; one flash operation per cold boot until T-13 passes.
- OpenOCD 500 kHz; UART 115200 8N1; I2C1 400 kHz with external 10 kΩ pull-ups.
- Factory backup must be available before destructive flash work.
- Do not implement fixed 35 Hz simulation before real timing measurements.
- `docs/` is read-only; raw captures stay local unless intentionally summarized.

## Host preflight

- UART path exists: `/dev/serial/by-id/usb-LMT_Ltd._SDK_1.1M_Debugger-if01-port0` → `ttyUSB1`.
- OpenOCD ports 3333/4444 are free.
- OpenOCD 0.12.0-01004-g9ea7f3d64-dirty; GDB 18.1.
- Doom combined SHA-256 `18ff8e78fce177428230e75c13c8af5c355a1c2ed76c3e84e3d18565ae331863`.
- Recovery hashes match the runbook.
- Expected factory backup `/tmp/opencode/sdk11m-backup/factory-sdk11m.bin` is absent.


## Operator decisions

- Read-only OpenOCD probe authorized.
- No factory backup available; operator explicitly accepted the risk of
  losing the unknown factory program before recovery/Doom flashing.
- OLED currently shows an unrelated program; UART output not captured.

## Current hardware state

- Two cold-boot `00_identity` attempts with the normal 500 kHz config failed
  with `Invalid ACK (0) in DAP response` at SRAM `0x20004048`; readback is all
  `0xFF`, so recovery is required.
- RAM-only write/read at `0x20004000` passes; DEV_ID is `0x20016419`.
- Next gate: cold boot and one recovery with
  `experiments/sdk11m-probe/openocd/sdk11m-f427-safe-flash.cfg` (100 kHz,
  reset-event overrides, `work-area-size 0`).
## Snapshot cutoff

This context describes the session up to `b2f6f4a`; later work (the `-Os`
board run, review fixes, pending reflash) is recorded in `summary.md`.
