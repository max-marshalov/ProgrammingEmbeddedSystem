# Doom board preparation

Date: 2026-11-26
Scope: `feature/doom-port`, SDK-1.1M Type 427, before first hardware run.

## Current state

The port already has a working QEMU/host path and a flash build. Hardware
behavior is not verified: boot from flash, OLED, keypad, I2C recovery and frame
time remain unmeasured. The current artifacts are 84,560 bytes of firmware and
436,014 bytes of assets; assets are read from `0x08040000`.

This report is repository research only. No build, test, board operation or code
change was performed.

## P0: remove known delivery and observability risks

1. **Package one flash image.** Code must occupy `0x08000000..0x08040000`;
   pad to 256 KiB, append `doom_assets.bin`, validate its size/magic/tables,
   and emit a SHA-256 manifest. The current asset produces a 698,158-byte
   combined image ending at `0x080AA72E`. Program it once after a cold power
   cycle as the conservative default. Avoid a second operation in the same
   power session until T-13 is revalidated.
2. **Repair I2C read/write sequencing.** In
   `examples/doom/src/platform_flash.luch:90-97`, `i2c_start_read()` clears ACK,
   but `i2c_start()`/`i2c_end()` never restore it. The measured C reference
   restores ACK before repeated START. NACK/AF is not classified in
   `i2c_wait_flag()` (`:66-78`), so a failed address phase can spin to timeout.
3. **Make OLED init and transfer failures visible.** `ssd1306_init()`
   (`:125-127`) does not generate the verified PCA9538 reset low pulse, and
   `ssd1306_flush()` (`:141-155`) ignores transfer results. Preserve unrelated
   PCA9538 bits and follow the measured high/low/high reset sequence in
   `experiments/sdk11m-probe/src/pca9538.c:62-78`.
4. **Align the bus parameters or test the differences.** The spec requires a
   100 kHz fallback, but the flash layer does not implement it. Internal
   pull-ups, GPIO speed and TRISE differ from the verified C driver; measure
   before treating any one difference as the failure cause.
5. **Add stage diagnostics.** The current `fail(2)` combines clock/platform,
   keypad and display. Record the last completed stage, I2C error counts and a
   progress marker in CCM. Keep the existing error word and add an ELF symbol
   or fixed map for the diagnostic block.
6. **Prepare timing and frame capture.** `platform_flash.ticks()` reads a word
   that is never incremented. Add DWT/SysTick timing for input, rendering, HUD,
   flush and whole-frame work. The host capture tools expect a CCM frame at
   `0x10008000`, while the flash layer keeps `FRAME` in SRAM; either expose the
   SRAM frame symbol to the capture script or move the frame to CCM.

## T-13: hypothesis to revalidate

T-13 records a real failed second flash operation, but it does not establish
that SDK-1.1M always requires a cold cycle. A defective board is one possible
explanation, not a finding. Until measured on the available board, keep the
one-operation-per-cold-boot rule as a conservative operating constraint.

Run a controlled revalidation before the first Doom flash:

1. Preserve the factory/known-good backup; never write option bytes and never
   use the Doom image for this experiment.
2. Use only small known-good probe images such as `00_identity` and
   `09_flash_info`.
3. Repeat three trials: cold power cycle → program image A → reset/run and
   readback/hash → program image B without a power cycle → readback/hash.
4. Record board identity, power/USB path, OpenOCD version, adapter speed,
   exact errors and recovery. Include `Invalid ACK (0)` and
   `Failed to read memory at 0x40023c10` as searchable signatures.
5. On failure, cold-cycle and restore a known-good image. Do not continue to
   the Doom image until recovery is proven.

If all three second operations succeed, record "T-13 not reproduced on this
board/setup" and retain the evidence; one board cannot establish a universal
rule. If failures recur, keep the cold-cycle rule for that setup and repeat
the comparison on a second board when one becomes available.

## Host preparation that can be completed now

- Build the combined image and a reproducible manifest without OpenOCD.
- Re-run the flash static/size checks and host logic/render checks; record the
  exact tool versions and commit.
- Generate short golden captures for spawn, firing and keypad movement. Do not
  use QEMU output as proof of OLED timing.
- Prepare the probe ladder and expected results from `sdk11m-probe`: identity,
  PLL168, OLED frame at 400 kHz, all 12 keys plus multi-key cases, and mixed
  OLED/keypad traffic.
- Prepare the OpenOCD runbook: 500 kHz, FT2232 `0403:6010`, UART by-id path,
  one programming operation per cold boot, readback/hash, and cold-cycle
  recovery to `00_identity`.
- Prepare the T-13 revalidation protocol and a result log; do not treat a
  single-board observation as a proven board invariant.
- Decide how the full board walkthrough will be driven. Current
  `platform_flash.tape_*` methods return zero, so an automated 3336-tick route
  needs a debugger input injector or a board-test entry; otherwise acceptance
  is manual.

## Options

| Option | What it proves | Main cost / failure mode | Reversibility |
| --- | --- | --- | --- |
| 1. Existing RAM probe ladder, no port changes | Board, debugger, clocks, CCM, OLED and keypad independently | Low effort; still proves nothing about Doom flash | No flash write |
| 2. Combined Doom + diagnostic image, one flash operation | Boot, assets, render and input end to end with localized failures | Medium effort; a bad first image may hide the failing stage without diagnostics | Cold cycle, restore known-good image |
| 3. Minimal Luch bring-up flash, then full Doom in a second cold session | Separates flash boot/I2C/OLED from game logic | Two prepared images and two cold power cycles | Each image has a narrow failure surface |
| 4. Write code+assets once, then iterate code from RAM | Fast flash-independent debug/render/timing iterations | Needs a 427 RAM link/entry and persistent valid assets; RAM budget must be checked | Recover by reprogramming the known combined image |
| 5. Host/QEMU hardening and fault injection only | Logic, asset boundaries, deterministic rendering and failure paths | No hardware risk, but cannot settle I2C rise time, OLED timing or real keypad behavior | Highest |

cLab is not a delivery option for this port: it is an F407 RAM contract with a
76 KiB window and a different completion protocol. It cannot accept the 436 KiB
asset payload or prove Type 427 flash boot.

## Final plan

The recommended delivery path remains option 2. T-13 is a hypothesis to test,
not a board invariant to assume.

| Phase | Work | Exit criterion |
| --- | --- | --- |
| 0. Baseline | Record commit/tool versions, board identity, power/USB path; preserve known-good backup | Reproducible manifest and recovery image |
| 1. Port P0 | Fix I2C sequencing/errors, OLED reset/flush, bus fallback, diagnostics and timing hooks | Focused host/static checks pass |
| 2. Artifact | Build the 698,158-byte combined image and SHA-256 manifest; prepare golden captures | Size/address/hash and host gates pass |
| 3. T-13 check | Run the three controlled second-program trials with probe images | Result log plus proven cold-cycle recovery |
| 4. Stand ladder | Run identity, PLL168, OLED, keypad and mixed-bus RAM probes | Every probe reaches its expected state |
| 5. First Doom flash | One combined-image program operation, readback/hash, reset | Spawn reached; stage/error/state captured |
| 6. Hardware budget | Verify OLED patterns, all keys, 100/400 kHz, per-stage and frame timing | Measured frame budget and zero unexplained bus errors |
| 7. Gameplay | Complete E1M1/E1M2; then implement and verify 35 Hz fixed timestep | Route, fps and timing acceptance pass |
| 8. Iteration | Use RAM loading for code iterations; update reflash policy from T-13 evidence | Runbook matches observed board behavior |

If T-13 is reproduced, keep one program operation per cold power cycle. If it
is not reproduced, normal reprogramming may be used with backups and readback
verification. The combined image remains useful in either case because it
keeps code and assets in one atomic artifact.

## Hardware acceptance checklist

- OpenOCD connects at 500 kHz; UART by-id path and cold-cycle recovery work.
- Combined image readback matches its SHA-256 manifest.
- Boot reaches spawn; stage marker and error word identify every failure.
- OLED shows all-off, checkerboard and a real game frame.
- All 12 keys and known multi-key combinations work; no I2C NACK/timeout growth.
- Measure 100 kHz fallback and 400 kHz steady state; compare full-frame time to
  the existing 23 ms reference.
- Measure render, HUD, flush and complete frame separately; calculate fps from
  elapsed time, not frames.
- Complete E1M1 and E1M2, or run the board-test route/injector if it was built.
- Implement fixed 35 Hz game timing only after these measurements identify the
  actual frame budget.
