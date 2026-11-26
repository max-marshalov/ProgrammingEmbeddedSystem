# Doom board run — 2026-11-26

Branch: `test/doom-board-bringup`  
HEAD: `b2f6f4a1bf25ce4c59cddc33d28d137a1de2e2ba`

## Preconditions

- SDK 1.1M Type 427 detected by OpenOCD as `stm32f427vit6.cpu`, Cortex-M4 r0p1.
- OpenOCD `0.12.0-01004-g9ea7f3d64-dirty`, adapter speed 500 kHz.
- UART path exists: `/dev/serial/by-id/usb-LMT_Ltd._SDK_1.1M_Debugger-if01-port0`.
- OpenOCD/GDB ports were free.
- Planned image hashes matched the runbook.
- Documented factory backup was absent. The operator explicitly accepted the
  risk before the first flash attempt.
- OLED showed an unrelated program; UART output was not captured.

## Read-only probe

OpenOCD connected and detected the F427 target. The requested
`mdw 0xE0042000 1` command exited zero but printed no value, so DEV_ID was left
for the identity probe.

## First `00_identity` flash attempt

Operator performed a cold power-cycle through DBG USB and authorized one
flash operation plus readback.

Image:

- `experiments/sdk11m-probe/build/flash427-pll168-00_identity/image.bin`
- 3500 bytes
- SHA-256 `9362541283af4d335b8b6aac20055d918f845a3c474f69dc6d2051a0630f9b14`

Result: **FAIL**.

Exact errors:

```text
Info : device id = 0x20016419
Info : flash size = 2048 KiB
Info : Dual Bank 2048 kiB STM32F42x/43x/469/479 found
Error: Invalid ACK (0) in DAP response
Error: Failed to write memory at 0x20004048
Error: error writing to flash at address 0x08000000 at offset 0x00000000
** Programming Failed **
```

Readback of 3500 bytes succeeded, SHA-256
`1d4e08a750e9098dd46c155be977f68c80708ca02f60aa07a76bf14ec1cf10e1`.
All 3500 bytes are `0xFF`.

Raw logs:

- `tmp/manual-run/20261126T173655/01-identity/program.log`
- `tmp/manual-run/20261126T173655/01-identity/readback.log`
- `tmp/manual-run/20261126T173655/01-identity/uart.log`
- `tmp/manual-run/20261126T173655/01-identity/readback.bin`

## Interpretation and next gate

The failure occurred during a DAP write to the SRAM work area at
`0x20004048`, before a successful flash write. It is not evidence of a Doom
firmware, asset-layout or OLED problem. The first 3500 bytes of flash are now
blank, so recovery is required.

Do not retry flash in the same power session. Next:

1. Operator cold power-cycle.
2. Change debugger USB port/topology if possible.
3. With operator approval, run a RAM-only write/read probe through OpenOCD.
4. Only after that probe passes, request approval for one `00_identity`
   recovery flash operation and verify its readback hash.
