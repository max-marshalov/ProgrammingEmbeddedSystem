# Summary

- Created `test/doom-board-bringup` from `feature/doom-port` at `b2f6f4a`.
- Host preflight passed; operator accepted proceeding without factory backup.
- Read-only OpenOCD detected STM32F427VIT6/Cortex-M4 at 500 kHz.
- Normal 500 kHz `00_identity` programming failed twice with
  `Invalid ACK (0) in DAP response` at SRAM `0x20004048`; readback all `0xFF`.
- RAM-only write/read passed; DEV_ID `0x20016419`.
- Safe-flash config (100 kHz, reset overrides, `work-area-size 0`) recovered
  the board: verify/readback hash passed, PC/MSP and UART `DONE code=0` OK.
- Current UID differs from the earlier stand record; treat as a potentially
  different board and keep measurements setup-specific.
- T-13 trial 1 was cancelled during program A; cancellation errors are not a
  board-failure result. Safe recovery restored the board again.
- RAM `08_oled` passed (94 ms@100 kHz, 24 ms@400 kHz, all rc=0); operator
  confirmed readable OLED text.
- T-13 trial 1 PASS with safe config: A and B both verified/read back and
  booted without an intervening power cycle.
- T-13 trial 2 PASS with safe config; A/B hashes, readbacks and UART passed.
- T-13 flash repeatability passed 3/3 with safe config; trial 3 also exposed a
  reset/I2C anomaly (`i2c_init=2`, `FAIL code=1`) that needs a clean OLED gate.
- Keypad all-12 passed once; hold/multi still unverified. Later RAM retry
  failed before ready with `I2C init=2` timeout; explicit operator instructions
  are in `tmp/manual-run/20261126T173655/KEYPAD_INSTRUCTIONS.md`.
- Clean keypad retry: explicit start signal worked, hold passed (2466 ms),
  but required full triple masks were not all captured; multi-touch incomplete.
- Operator waived further keypad multi-touch testing; RAM `24_bus_mix` passed
  20 loops/errors0/cycles338146646, CRC OK, DONE code0.
