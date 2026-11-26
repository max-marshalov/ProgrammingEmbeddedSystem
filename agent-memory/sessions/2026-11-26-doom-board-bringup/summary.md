# Summary

- Created `test/doom-board-bringup` from `feature/doom-port` at `b2f6f4a`.
- Host preflight passed; operator accepted proceeding without factory backup.
- Read-only OpenOCD detected STM32F427VIT6/Cortex-M4 at 500 kHz.
- Two cold-boot `00_identity` attempts with the normal 500 kHz config failed:
  `Invalid ACK (0) in DAP response` at SRAM `0x20004048`; readback all `0xFF`.
- RAM-only write/read passes; DEV_ID `0x20016419`.
- Recovery must use `sdk11m-f427-safe-flash.cfg` after a new cold boot.
- Evidence: `research/doom-board-run-2026-11-26.md`.
