# Execution log

## Stage 0 — baseline and recovery

- Branch clean before implementation: `feature/doom-port`.
- Recorded tool versions and missing board serial in
  `research/doom-board-baseline.md`.
- Rebuilt local recovery `00_identity`: 3500 B, SHA-256
  `9362541283af4d335b8b6aac20055d918f845a3c474f69dc6d2051a0630f9b14`.

## Stage 1 — flash I/O

- Hardened repeated-START ACK handling, I2C errors, PCA9538 reset and OLED
  flush; added measured OLED init and 100 kHz fallback.
- Commit `68fdd9fee86e50d38995a368b1052688c05c3c8d`.

## Stage 2 — diagnostics and timing

- Moved framebuffer to CCM, added state/stage/errors/frame timing and DWT.
- Commit `b6eff30ebbc5dbf07bdaff52488637a9720102cc`.
- Later added DWT wrap tracking in
  `efb7bf7f0cff57a90e25b79410bd903aafac98e7`.

## Stage 3 — autopilot and image

- Added CCM tape/result autopilot and distinct fail codes.
- Commit `3df28b89216fff96b0ddcc9d9374f1065d6e0ac4`.
- Added validated combined-image builder and tests.
- Commit `106e8578fb248b6f7f35bc100588e737ba5296ce`.

## Stage 4 — board tooling

- Added capture tool, tests, runbook, baseline and explicit run state.
- Commit `efb7bf7f0cff57a90e25b79410bd903aafac98e7`.
- Built combined image locally and verified firmware prefix/padding/assets.

## Not run

No board/cLab command, T-13 trial, hardware acceptance check or full Doom suite.
