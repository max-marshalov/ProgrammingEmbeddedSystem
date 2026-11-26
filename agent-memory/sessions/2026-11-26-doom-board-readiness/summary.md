# Session summary

## Goal

Prepare the Doom flash port for SDK 1.1M testing and execute all no-board work
atomically. Overall goal evolution: research and options → T-13 revalidation
plan → implementation, runbook and final report.

## Completed

- Plan/report: `research/doom-board-preparation.md`,
  `research/doom-board-preparation-execution.md`,
  `research/doom-board-baseline.md`.
- I2C sequencing/errors, PCA9538 OLED reset, measured OLED init, 100 kHz
  fallback and observable flush failures.
- CCM framebuffer, CCM diagnostics, per-frame DWT cycles and wrap tracking.
- Deterministic CCM-tape autopilot for E1M1→E1M2 and E1M2.
- Combined image builder with DLCH validation and SHA-256 sidecar.
- `examples/doom/BOARD_RUN.md`, `examples/doom/tools/board_capture.py` and
  focused tests.

## Atomic commits

- `9a21c01bc60b25af95d7f548efb9e861c7dd7d96` plan/T-13
- `68fdd9fee86e50d38995a368b1052688c05c3c8d` I2C/OLED
- `b6eff30ebbc5dbf07bdaff52488637a9720102cc` diagnostics/timing
- `3df28b89216fff96b0ddcc9d9374f1065d6e0ac4` autopilot
- `106e8578fb248b6f7f35bc100588e737ba5296ce` combined image
- `efb7bf7f0cff57a90e25b79410bd903aafac98e7` capture/runbook

## Verification

- `test_flash_build.sh`: pass.
- `test_size.sh`: pass; firmware 102336, assets 436014, data+bss 43952.
- `test_flash_image.py`: 15 pass.
- `test_board_capture.py`: 3 pass.
- Python byte-compilation and real combined-image build/byte comparison:
  pass.
- Combined image: 698158 B, SHA-256
  `b2c1f8cf8acaee734d4a52ded8cacb12fc28ebb282ceda46bea2f512afc5c070`.

## Remaining

Hardware-only: T-13 trials, OLED/keypad, I2C stability/fallback, FPS, manual and
autopilot board walkthroughs, warm reset/reconnect. Fixed 35 Hz remains
deferred. Full Doom suite was not run; focused checks cover the changed flash,
packaging and tooling surface.
