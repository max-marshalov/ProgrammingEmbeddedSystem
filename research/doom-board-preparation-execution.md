# Doom board-readiness execution report

Date: 2026-11-26. Branch: `feature/doom-port`.
Scope: execute every item in `research/doom-board-preparation.md` that does
not require an SDK 1.1M board. No board or cLab command was run.

## Commits

| Commit | Change |
|---|---|
| `9a21c01bc60b25af95d7f548efb9e861c7dd7d96` | board bring-up plan and T-13 revalidation |
| `68fdd9fee86e50d38995a368b1052688c05c3c8d` | I2C sequencing/errors, OLED reset/flush, 100 kHz fallback |
| `b6eff30ebbc5dbf07bdaff52488637a9720102cc` | CCM framebuffer, staged diagnostics and DWT timing |
| `3df28b89216fff96b0ddcc9d9374f1065d6e0ac4` | deterministic board autopilot mode |
| `106e8578fb248b6f7f35bc100588e737ba5296ce` | one combined firmware+assets image and SHA-256 sidecar |
| `efb7bf7f0cff57a90e25b79410bd903aafac98e7` | board capture tool, extended timing, runbook and baseline |

## Implemented without hardware

### Flash I2C and OLED

- Read transactions restore ACK before a repeated START; NACK/AF, timeout and
  bus errors are classified instead of waiting indefinitely.
- Keypad reads preserve/restore the I2C error state around the PCA9538 rest
  write.
- OLED reset uses PCA9538 pin 0 with a high/low/high pulse and
  read-modify-write, matching the measured C probe.
- OLED initialization uses the measured SSD1306 sequence; flush errors reach
  the entry point.
- 400 kHz is primary; peripheral initialization retries at 100 kHz.
- External 10 kΩ pull-ups are required; GPIO internal pull-ups are not enabled.

### Diagnostics and timing

- Framebuffer moved from SRAM to CCM `0x10008000`, freeing 1024 bytes of SRAM.
- CCM `0x10008400..0x10008440` reports state, fail code, stage, frame count,
  I2C errors, per-frame cycle costs, input mask, bus speed and DWT wrap count.
- DWT runs at 168 MHz; firmware tracks 32-bit wraps so captures longer than
  25.56 s remain measurable.
- State is explicit: 0 init, 1 run, 2 autopilot done. Initialization, render,
  flush and keypad failures have distinct fail codes.

### Board autopilot

- CCM tape `0x10000004=0xA5` selects autopilot; `0x10000008` selects map 0/1.
- Existing route logic drives E1M1→E1M2 or E1M2 alone; result words report HP,
  ammo, keys, completed levels, position and route progress.
- Invalid map, 4000-tick timeout, missing next level and respawn failure are
  explicit failures.
- This does **not** implement the deferred fixed 35 Hz timestep. The current
  game still advances one tick per rendered frame, so game speed remains FPS
  dependent until `tasks/T-20261126-doom-fixed-timestep.md` is executed.

### Combined image

- `examples/doom/tools/build_flash_image.py` pads firmware to `0x08040000`,
  appends the DLCH asset container and writes a SHA-256 sidecar.
- It validates the same runtime asset limit (`TOTAL <= 0x80000`), header,
  counts, table/sky ranges and exact container length.
- Current local artifacts:

| Artifact | Bytes | SHA-256 |
|---|---:|---|
| `examples/doom/build/doom-flash.bin` | 102336 | `dc5174983acbd1a5b24488112a948ba1bec3e1a2352ace7a4cc091e8f32c0ef8` |
| `examples/doom/build/doom-combined.bin` | 698158 | `b2c1f8cf8acaee734d4a52ded8cacb12fc28ebb282ceda46bea2f512afc5c070` |
| `examples/doom/assets/doom_assets.bin` | 436014 | `08841ea05c8ca9269bf3d9b7143b19c522ac81b586ad070a5e6198c13022ba46` |

The combined image ends at `0x080AA72E`, inside bank 1. Firmware ELF:
text 77280, data 25056, bss 18896; data+bss 43952 bytes.

### Recovery, runbook and capture

- `examples/doom/BOARD_RUN.md` contains cold-boot recovery, one-operation
  combined flashing, readback/hash verification, the RAM probe ladder,
  diagnostics/fail-code tables, acceptance observations and the T-13 protocol.
- Minimal recovery image `00_identity` was rebuilt locally: 3500 B, SHA-256
  `9362541283af4d335b8b6aac20055d918f845a3c474f69dc6d2051a0630f9b14`.
- `examples/doom/tools/board_capture.py` starts OpenOCD at 500 kHz, writes the
  CCM tape, resets the target, waits for manual duration or autopilot state 2,
  and saves CCM, framebuffer, DWT and decoded JSON.
- Timeout captures the last visible CCM/DWT state before exiting nonzero.
- Baseline and tool versions are recorded in `research/doom-board-baseline.md`.

## Verification run

All checks below were run after the corresponding final code edit:

- `sh examples/doom/tests/test_flash_build.sh` — pass.
- `sh examples/doom/tests/test_size.sh` — pass; firmware 102336 B, assets
  436014 B, data+bss 43952 B.
- `python3 -m unittest discover -s examples/doom/tests -p 'test_flash_image.py' -v`
  — 15 tests pass.
- `python3 -m unittest discover -s examples/doom/tests -p 'test_board_capture.py' -v`
  — 3 tests pass.
- `python3 -m py_compile` for both new tools and their tests — pass.
- Real combined-image build — pass; firmware prefix, zero padding and asset
  suffix compared byte-for-byte; SHA-256 sidecar verified.

No full Doom suite was run: the changes are flash-profile, packaging and
board-tooling changes, and the focused checks above cover them. No hardware
claim is inferred from these checks.

## Still blocked on hardware

1. T-13 three-trial A/B reflash test, including the possible defective-board
   hypothesis.
2. OLED image/orientation/striping, all 12 keypad keys and multi-touch.
3. 400 kHz stability, NACK/timeout/bus counters and 100 kHz fallback behavior.
4. Measured FPS and per-phase cycle budget; target 15–24 FPS, minimum 10 FPS.
5. Manual E1M1 play and both autopilot walkthrough cases on the real board.
6. Warm reset/reconnect behavior without reflashing.

## Recommended next steps

1. Cold power-cycle and run `00_identity`; verify UART identity and readback
   hash.
2. Run RAM `17_keypad`, then RAM `24_bus_mix` before touching Doom flash.
3. Execute the T-13 protocol in `examples/doom/BOARD_RUN.md`; keep the
   conservative one-operation rule unless three clean trials are recorded.
4. Program `examples/doom/build/doom-combined.bin` once at `0x08000000`;
   verify readback hash `b2c1f8cf8acaee734d4a52ded8cacb12fc28ebb282ceda46bea2f512afc5c070`.
5. Capture manual mode, autopilot map 0 and autopilot map 1; inspect
   `capture.json`, frame and logs.
6. If timing misses the target, use the recorded input/render/HUD/flush cycle
   split before changing engine behavior. Implement fixed 35 Hz only after
   the first real measurement, as the existing task requires.
