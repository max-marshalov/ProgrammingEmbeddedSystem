# Reasoning

## Why scan before writing the OLED driver

The schematic gives expected addresses, but the board is the source of
truth. A scan separates "the bus and pins work" from "the SSD1306
command sequence is correct". It also found five devices on the same
bus that the spec does not enumerate, including two unidentified
addresses.

## Why reset through PCA9538

The OLED has no dedicated MCU pin for reset in this design; P0 of the
PCA9538 at `0x70` drives it. The driver changes only the P0 config and
output bits, so it does not disturb the keypad expander at `0x71`.
The reset pulse is short (2 ms low) and followed by 10 ms high before
the init sequence.

## Why 100 kHz is the default

The board has 10 kΩ pull-ups. 400 kHz worked for five full frames, but
the margin is small. A portable runtime should start at 100 kHz and
treat 400 kHz as an explicit fast mode with fallback, not the default.
The measured frame times (94 ms vs 23 ms) make the tradeoff visible.

## Why a separate flash image

`08_oled` is a test sequence: all-on, checkerboard, 400 kHz repeats.
For a flash smoke test the useful artifact is the opposite: one frame,
static information, no timing experiments, minimal I2C traffic and
current draw. `09_flash_info` also prints reset cause, clock and I2C
status over UART, so the screen can be checked independently of the
host.

## Flash failure model

The failure is transport/state, not image logic. `Invalid ACK` appears
while OpenOCD loads the flash algorithm into SRAM (`0x20004048`) or
reads `FLASH_CR`; the image never runs. A failed erase can leave
`FLASH_CR.SER` set (`0x00000002`) and the first flash bytes `0xFF`.
A cold DBG USB power cycle restores programmability; the next single
program succeeds. Moving to a different USB port also coincided with
recovery, so the host port/power path is a suspect, not a proven cause.

The operational rule is therefore: one flash program per cold boot,
verify the image, read it back, and keep `00_identity` as the recovery
image. T-13 turns this into a checked wrapper.

## Bugs and lessons

- **UART register map:** already fixed in the previous session; the F4
  USART map is SR/DR/BRR/CR1, not the F1/F7 layout.
- **Flash work area:** `0x20004000` is the OpenOCD algorithm area, not
  general application memory.
- **Reset-cause flags are sticky.** `RCC_CSR` is read without clearing
  `RMVF`, so `RESET` shows accumulated `POR/BOR/PIN` flags; this is
  documented as a limitation of the current image.
- **A second flash operation is not safe even at 500 kHz.** The cold
  boot, not the adapter speed, is the reliable reset.
