# Summary

- Created `test/doom-board-bringup` from `feature/doom-port` at `b2f6f4a`.
- Host preflight passed; operator accepted proceeding without factory backup.
- Read-only OpenOCD detected STM32F427VIT6/Cortex-M4 at 500 kHz.
- First cold-boot `00_identity` flash attempt failed: `Invalid ACK (0) in DAP
  response`, SRAM write `0x20004048`; 3500-byte readback is all `0xFF`.
- Board requires recovery. No same-session retry; RAM-only DAP probe is next
  after operator cold boot/USB topology change.
- Evidence: `research/doom-board-run-2026-11-26.md`.
