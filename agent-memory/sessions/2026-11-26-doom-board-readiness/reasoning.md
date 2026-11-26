# Reasoning notes

## Flash sequencing

The Luch I2C read path cleared ACK before the repeated START needed by SSD1306
and PCA9538. The verified C probe restores ACK first. Stage 1 changed
`i2c_start_mode()` to restore ACK before START and makes read/write/end failures
observable.

## OLED reset and flush

The measured PCA9538 routine pulses pin 0 high/low/high and preserves other
bits. Stage 1 uses read-modify-write and a measured SSD1306 init sequence.
Flush errors now fail code 6 instead of looking like a black screen.

## Memory and timing

Moving the 1024-byte framebuffer to CCM frees SRAM and creates a second SRAM
frame. DWT wraps every 25.56 s; autopilot can exceed that, so the firmware
tracks wraps and capture reconstructs a 64-bit cycle count.

## Combined image

One padded firmware+asset image avoids relying on two sequential flash
operations. This is conservative while T-13 is being revalidated; it does not
prove that one-operation-per-cold-boot is universal.

## Remaining uncertainty

No OLED/keypad/I2C/FPS behavior is hardware-verified. `board_capture.py` has
host tests and a dry run, but its real OpenOCD target path is still unproven.
The current autopilot still ties game speed to FPS.
