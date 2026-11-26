# Execution log

## Stage 0 — host preflight

- Branch `test/doom-board-bringup`, HEAD `b2f6f4a`.
- Serial device present; OpenOCD/GDB ports free.
- All planned image hashes match.
- Factory backup absent at `/tmp/opencode/sdk11m-backup/factory-sdk11m.bin`.

## Stage 1 — read-only board probe

- OpenOCD 500 kHz detected `stm32f427vit6.cpu` and Cortex-M4 r0p1.
- `mdw 0xE0042000 1` returned no printed value; command exited zero.
- Operator: OLED shows an unrelated program; no UART capture.
- Operator accepted the no-backup risk for subsequent recovery flashing.
- Next: operator cold power-cycle, then one `00_identity` flash operation.

## Stage 2 — first recovery flash attempt

- Operator cold-cycled DBG USB and authorized one `00_identity` program.
- OpenOCD reported `device id = 0x20016419`, flash 2048 KiB.
- Program failed: `Invalid ACK (0) in DAP response`; write to `0x20004048`.
- Readback 3500 B succeeded; all bytes `0xFF`; SHA-256
  `1d4e08a750e9098dd46c155be977f68c80708ca02f60aa07a76bf14ec1cf10e1`.
- Raw logs: `tmp/manual-run/20261126T173655/01-identity/`.
- Stopped; operator cold boot/USB change and RAM-only probe required next.

## Stage 3 — RAM probe and second failed recovery

- Operator cold-cycled again; USB port unchanged.
- RAM-only OpenOCD write/read at `0x20004000` returned `0x12345678`;
  DEV_ID `0x20016419`.
- Second authorized `00_identity` attempt failed identically at `0x20004048`.
- Readback remained all `0xFF`; logs in `03-identity-recovery/`.
- Found existing safe recovery config: 100 kHz, reset-event overrides,
  `work-area-size 0`; next attempt requires a new cold boot.

## Stage 4 — successful safe-flash recovery

- Operator cold-cycled and authorized one safe-config `00_identity` program.
- Safe config: 100 kHz, reset-event overrides, `work-area-size 0`.
- Program/verify/readback passed; hash `9362541283af4d335b8b6aac20055d918f845a3c474f69dc6d2051a0630f9b14`.
- PC `0x080005a2`, MSP `0x20030000`; UART showed PLL168, DEV_ID `0x419`,
  flash 2048 KiB, all memory tests OK and `DONE code=0`.
- Current UID `003a00313039510a38303439` differs from the earlier stand UID;
  treat this as potentially a different board.
- Next: RAM `17_keypad`/`24_bus_mix`, then safe-config T-13 trials.

## Stage 5 — interrupted T-13 and OLED verification

- T-13 trial 1 was cancelled during program A at the operator's request.
  OpenOCD ended with `LIBUSB_ERROR_INTERRUPTED` / MPSSE flush `-4`; no process
  remained. This is cancellation, not a reproduced T-13 result.
- Another cold boot plus safe recovery restored `00_identity` and readback.
- Direct `run_ram.sh` invocation failed with `Permission denied`; invoking it
  through `bash` loaded RAM `08_oled` successfully.
- OLED: all draws rc=0, 94 ms@100 kHz, 24 ms@400 kHz, `DONE code=0`; operator
  confirmed readable `LUCH / F427 / I2C OK / 128X64`.
- Next: resume T-13 one trial at a time with safe config.

## Stage 6 — T-13 trial 1

- New operator cold boot; safe-config A program/verify/readback passed.
- Reset/UART confirmed `00_identity` `DONE code=0`.
- Without power-cycle, safe-config B program/verify/readback passed.
- Reset/UART confirmed `09_flash_info` I2C/OLED init/flush 0 and ready.
- Trial result PASS; raw logs `tmp/manual-run/20261126T173655/07-t13-trial1/`.

## Stage 7 — T-13 trial 2

- New operator cold boot; safe-config A program/verify/readback/UART passed.
- Without power-cycle, safe-config B program/verify/readback/UART passed.
- B reported I2C/OLED init and flush 0, `FLASH_INFO ready`.
- Trial result PASS; raw logs `tmp/manual-run/20261126T173655/08-t13-trial2/`.

## Stage 8 — T-13 trial 3 and overall result

- New operator cold boot; safe-config A/B program/verify/readback passed.
- T-13 second-operation failure not reproduced in 3/3 trials.
- B UART second boot reported `i2c_init=2`, `FLASH_INFO FAIL code=1`; runtime
  anomaly recorded separately from the flash PASS.
- Raw logs `tmp/manual-run/20261126T173655/09-t13-trial3/`.
- Next gate: cold boot only and require readable OLED before further tests.

## Stage 9 — keypad runs and explicit operator instructions

- First `17_keypad`: all 12 keys down/up, CRC OK; hold/multi not captured.
- Repeat reached ready but no start key; no scan.
- Wrote `tmp/manual-run/20261126T173655/KEYPAD_INSTRUCTIONS.md` with row/column
  mapping and explicit start signal.
- Next run failed before ready: `I2C init=2` (`I2C1_ERR_TIMEOUT`).
- No flash operation during RAM attempts; next gate is cold boot + OLED check.

## Stage 10 — clean keypad retry

- Cold boot + readable OLED gate passed; RAM keypad I2C init0.
- Explicit `СТАРТ СЕЙЧАС` / window / done notifications worked.
- Hold id0 2466 ms passed; required full triple masks were not all captured.
- Trace CRC OK, DONE code0; multi-touch acceptance still incomplete.

## Stage 11 — keypad waiver and bus_mix pass

- Operator declined another keypad repeat and authorized continuing.
- All-12 and hold passed; full multi-touch remains waived/unverified.
- RAM `24_bus_mix`: 20 loops, errors0, cycles338146646, CRC OK, DONE code0.
- RAM I2C/OLED gate cleared; next is combined Doom flash after cold boot.

## Stage 12 — first Doom flash stopped and recovered

- Combined Doom started with `work-area-size 0`; after about 9 minutes only
  `Programming Started` was visible. Operator chose stop/optimize.
- Cold boot showed partial random OLED pixels; safe `00_identity` recovery
  restored the expected 3500-byte image/hash.
- Raw logs `16-doom-flash/`, `17-doom-recovery/`.

## Stage 13 — safe block-write work area and Doom flash PASS

- New `sdk11m-f427-safe-workarea.cfg`: 100 kHz reset overrides plus 0x1000-byte
  work area at SRAM1 `0x20008000`, backup off.
- `00_identity` program/verify 3 s, readback 4.85 s, hash PASS.
- Combined Doom 698158 B program/verify 126 s, readback 214.34 s, byte-for-byte
  and SHA `18ff8e78fce177428230e75c13c8af5c355a1c2ed76c3e84e3d18565ae331863` PASS.
- Raw logs `18-workarea-test/`, `19-doom-flash-fast/`.

## Stage 14 — first Doom manual capture

- `board_capture.py` was fixed to launch OpenOCD from repo root and preserve
  the selected config's adapter speed.
- Manual 20 s: state1/error0, 57 frames, 2.823 FPS, flush97.55 ms, I2C 100 kHz,
  one NACK, stage23; render231.66 ms, HUD1.47 ms, input5.23 ms.
- Firmware runs, but performance acceptance FAIL (<10 FPS). OLED image still
  awaits operator confirmation; autopilot cannot finish map0 within450 s at
  this FPS. Raw logs `20-manual/`.
