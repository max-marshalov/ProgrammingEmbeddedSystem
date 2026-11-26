# Specification analysis

## Contract updates

`specs/2026-11-25-doom-port.md` now defines the board bring-up contract:

- Combined firmware+assets image, firmware padded to `0x08040000`, SHA-256
  sidecar and readback verification.
- I2C ACK restored before repeated START; AF/NACK, timeout and bus errors are
  distinct; flush/keypad failures reach entry fail codes.
- PCA9538 pin 0 high/low/high OLED reset; measured SSD1306 init; 400 kHz with
  100 kHz peripheral-init fallback; external 10 kΩ pull-ups required.
- CCM framebuffer `0x10008000`, diagnostics `0x10008400..0x10008440`,
  per-frame cycle counters and DWT wrap count.
- CCM tape `0x10000004=0xA5`, map `0x10000008`, autopilot result words
  `0x10008460..0x1000847C`, state 0/1/2 semantics.
- T-13 remains a hypothesis to test, not a proven board-wide law.

## Runtime/tool agreement

`examples/doom/src/asset.luch` permits asset container `TOTAL <= 0x80000`.
`examples/doom/tools/build_flash_image.py` enforces the same limit separately
from the larger physical flash capacity so the tool cannot create an image the
runtime rejects.

## Deferred contract

Fixed 35 Hz simulation remains unimplemented. Board measurements must precede
that change. cLab has no Doom profile and is unsuitable.

## Review remediation contract

- OLED init is the measured 25-byte sequence with `0xA1`.
- SHA-256 sidecar verification runs from the combined-image directory.
- Capture timeout is 450 s and exit status encodes manual/autopilot success.
- Diagnostics reset precedes autopilot map validation.
- Stage 0 means diagnostics reset/tape validation; 23 render and 24 HUD.
