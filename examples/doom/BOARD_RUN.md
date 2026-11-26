# SDK 1.1M board runbook for Doom

This file is the board-side companion to
[`specs/2026-11-25-doom-port.md`](../../specs/2026-11-25-doom-port.md).
Measured board results are recorded in
[`research/doom-board-run-2026-11-26.md`](../../research/doom-board-run-2026-11-26.md).

## 1. Safety and setup

- Target: SDK 1.1M Type 427, STM32F427VIT6, 2 MiB dual-bank flash.
- Debugger: FT2232, USB `0403:6010`; use the safe-work-area config at 100 kHz.
- UART: `/dev/serial/by-id/usb-LMT_Ltd._SDK_1.1M_Debugger-if01-port0`,
  115200 8N1.
- I2C1: SCL PB8, SDA PB9, 400 kHz target, external 10 kΩ pull-ups to 3V3.
- OLED SSD1306 at `0x3C`; its reset is PCA9538 `0x70` pin 0.
- PCA9538 keypad expander at `0x71`; keypad is active-low.
- Do not write option bytes, unlock the option-byte block, or erase the
  factory backup.
- Keep the factory dump outside Git:
  `/tmp/opencode/sdk11m-backup/factory-sdk11m.bin`, SHA-256
  `847828ff99d899072a8c0e66bd7b53152edb39003f6ea6a0be0590fb9b60fbc5`.
- Before the first Doom flash operation, cold power-cycle the board.

## 2. Build one combined image

Run from `examples/doom/`:

```sh
LUCH=${LUCH:-$PWD/../../compiler/dist/linux/luch/bin/luch}
mkdir -p build
"$LUCH" src/main.luch --profile flash --llvm-bin /usr/bin \
  -o build/doom-flash.bin
python3 tools/build_flash_image.py \
  --firmware build/doom-flash.bin \
  --assets assets/doom_assets.bin \
  --out build/doom-combined.bin
(cd build && sha256sum -c doom-combined.bin.sha256)
stat -c 'combined size: %s bytes' build/doom-combined.bin
```

The image has three regions:

| Region | Address | Source |
|---|---:|---|
| Firmware and vectors | `0x08000000` | `build/doom-flash.bin` |
| Padding | `0x08000000 + firmware_size` | zero bytes |
| Assets | `0x08040000` | `assets/doom_assets.bin` |

Program the combined image in one OpenOCD invocation. Do not program firmware
and assets as two consecutive operations on the same cold boot until T-13 has
been revalidated.

```sh
SIZE=$(stat -c %s build/doom-combined.bin)
openocd -f ../../experiments/sdk11m-probe/openocd/sdk11m-f427-safe-workarea.cfg \
  -c "program build/doom-combined.bin 0x08000000 verify reset exit"

# Readback is a debugger read, not another flash operation.
openocd -f ../../experiments/sdk11m-probe/openocd/sdk11m-f427-safe-workarea.cfg \
  -c "init; dump_image build/doom-readback.bin 0x08000000 $SIZE; shutdown"
cmp build/doom-combined.bin build/doom-readback.bin
sha256sum build/doom-combined.bin build/doom-readback.bin
```

Record both hashes and the exact image size in the run log.

Measured on the connected Type 427 board: the 3,500-byte `00_identity`
program/verify took 3 s and readback 4.85 s; the 698,158-byte Doom image took
126 s and readback 214.34 s. The previous `work-area-size 0` path was stopped
after about 9 minutes because it cannot use block writes.

## 3. Recovery images

Build these before connecting to the board:

```sh
cd ../../experiments/sdk11m-probe
make -s PROFILE=flash427 CLOCK=pll168 PROBE=00_identity -j4
make -s PROFILE=flash427 CLOCK=pll168 PROBE=09_flash_info -j4
```

Known local artifacts:

| Image | Size | SHA-256 |
|---|---:|---|
| `flash427-pll168-00_identity/image.bin` | 3500 | `9362541283af4d335b8b6aac20055d918f845a3c474f69dc6d2051a0630f9b14` |
| `flash427-pll168-09_flash_info/image.bin` | 6436 | `24219b1740e875763593fdb15cb2152b68e96bfd64547d0a7ba00a100de79a06` |

Recovery procedure after any failed experiment:

1. Cold power-cycle.
2. Program `00_identity` once and verify readback/hash.
3. Confirm `DEV_ID 0x419`, 2048 KiB flash and expected UART identity.
4. Only then start the next experiment.

`09_flash_info` is optional; `00_identity` is the minimal recovery image.

### Safe-flash recovery fallback

On 2026-11-26 the normal 500 kHz config failed twice before the first flash
write with `Invalid ACK (0)` and `Failed to write memory at 0x20004048`.
After a new cold boot, the measured recovery config programmed and verified
`00_identity`:

```sh
openocd -f ../../experiments/sdk11m-probe/openocd/sdk11m-f427-safe-flash.cfg \
  -c "program ../../experiments/sdk11m-probe/build/flash427-pll168-00_identity/image.bin 0x08000000 verify reset exit"
```

That config uses 100 kHz, reset-start/reset-init overrides and
`work-area-size 0`. Warnings about no working area and single memory accesses
are expected; the operation is slower. Never retry a failed normal-config
program in the same power session: cold-cycle first, then use this fallback.

Before T-13 or the first Doom flash, run RAM `08_oled` and require visible,
readable output. A blank OLED under `00_identity` is expected because that
probe does not drive the display, but it is not sufficient evidence that the
OLED path works.

## 4. Host capture tool

`tools/board_capture.py` starts OpenOCD, restores a 12-byte CCM tape, resets
the target, and captures CCM plus DWT. It does not program flash.

Dry-run without hardware:

```sh
python3 tools/board_capture.py --mode manual --dry-run \
  --out build/capture-dry-manual
python3 tools/board_capture.py --mode autopilot --map 0 --dry-run \
  --out build/capture-dry-auto
```

Manual run:

```sh
python3 tools/board_capture.py --mode manual --seconds 15 \
  --out captures/manual-e1m1
```

The debugger clears the autopilot magic. While it runs, press `2/4/6/8` to
move/turn, `5` to fire and `0` to use. The capture stops OpenOCD and writes:

- `ccm.bin`: CCM `0x10000000..0x10008800`;
- `frame.bin`: the final 128×64 1-bit framebuffer;
- `dwt.bin`: raw `DWT_CYCCNT`;
- `capture.json`: decoded diagnostics and average FPS;
- `openocd.log`, `gdb.log`: exact tool output.

Autopilot run of E1M1 then E1M2:

```sh
python3 tools/board_capture.py --mode autopilot --map 0 --timeout 450 \
  --out captures/auto-e1m1-e1m2
```

Autopilot run starting at E1M2:

```sh
python3 tools/board_capture.py --mode autopilot --map 1 --timeout 450 \
  --out captures/auto-e1m2
```

For autopilot, expect `state=2`, `error=0`, `route_done=1`, and
`completed=2` from map 0 or `completed=1` from map 1. A timeout still attempts
to save the last visible state, then exits nonzero.

The default timeout is 450 s: 400 s for 4000 ticks at the minimum accepted
10 FPS plus 50 s margin. The tool exits zero only when manual capture reaches
`state=1,error=0` or autopilot reaches `state=2,error=0,route_done=1`; firmware
errors, incomplete routes and timeouts exit nonzero.

## 5. Diagnostics map

All addresses are in CCM and survive debugger reset.

| Address | Meaning |
|---:|---|
| `0x10000004` | autopilot magic `0xA5` |
| `0x10000008` | autopilot starting map 0/1 |
| `0x10008000` | 1024-byte framebuffer |
| `0x10008400` | state: 0 init, 1 run, 2 autopilot done |
| `0x10008404` | fail code |
| `0x10008408` | low 32-bit millisecond counter |
| `0x1000840C` | stage |
| `0x10008410` | completed frame count |
| `0x10008414/18/1C` | I2C NACK/timeout/bus-error counts |
| `0x10008420/24/28/2C/30` | input/render/HUD/flush/total cycles for last frame |
| `0x10008434` | last input mask |
| `0x10008438` | negotiated I2C speed, expected `400000` |
| `0x1000843C` | last I2C error class |
| `0x10008440` | DWT wrap count |
| `0x10008460/64/68/6C` | autopilot HP/ammo/keys/completed |
| `0x10008470/74/78/7C` | autopilot x/y/route index/route done |

The DWT counter wraps every 25.56 s at 168 MHz. Firmware increments the wrap
counter, so `capture.py` reconstructs elapsed cycles across wraps.

Stage values:

| Stage | Work |
|---:|---|
| 0 | diagnostics reset and tape validation |
| 1 | clock |
| 2 | timing |
| 3 | I2C 100 kHz panel init |
| 4 | GPIO/peripherals |
| 5 | init complete (400 kHz armed or fallback selected) |
| 10/11/12 | asset validation/spawn/render init |
| 20 | frame begin |
| 21 | input |
| 22 | player/actors |
| 23 | render |
| 24 | HUD |
| 25 | flush |

Fail codes:

| Code | Meaning |
|---:|---|
| 2 | clock/platform initialization |
| 3 | asset validation |
| 4 | player spawn |
| 5 | renderer initialization |
| 6 | OLED flush |
| 7 | frame render |
| 8 | keypad/I2C input |
| 9 | invalid autopilot map |
| 10 | autopilot exceeded 4000 ticks |
| 11 | no next level after completed E1M1 |
| 12 | autopilot respawn failed |

## 6. Acceptance observations

Record at least:

- manual: state 1, error 0, frame count increasing, last input changing;
- OLED: complete 128×64 image, correct orientation, no intermittent stripes;
- keypad: all 12 keys, including `5` fire and `0` use; test two-key combinations;
- I2C: NACK/timeout/bus counters remain zero at 400 kHz;
- autopilot: both route cases finish with the expected `completed` value;
- timing: measured average FPS, last-frame input/render/HUD/flush/total cycles;
- target: 15–24 FPS; minimum acceptance: 10 FPS;
- stability: no HardFault, reset loop, I2C stall, or silent blank display;
- warm run: reset and capture again without reflashing to expose state/reset
  assumptions.

Init brings the panel up at 100 kHz, then arms 400 kHz and probes the panel
with `0x00`, `0xAF`. If the probe fails, the firmware keeps running at 100 kHz.
Record `i2c_speed_hz=100000`; do not report the 400 kHz timing target as met.

## 7. T-13 revalidation protocol

T-13 is the historical observation that a second flash operation on the same
power cycle can fail with `Invalid ACK`. A defective board is a plausible
alternative explanation; this protocol distinguishes the two.

Preconditions:

- record board serial/DEV_ID, USB topology, power source, OpenOCD build,
  adapter speed 500 kHz, and exact host date;
- verify both probe hashes from section 3;
- cold power-cycle before every trial;
- never write option bytes;
- note that the historical T-13 observation used 500 kHz. The 2026-11-26
  trials used the safe-workarea configuration (100 kHz reset/program);
  500 kHz was not re-tested, so do not cite those trials as 500 kHz evidence.

For each of three trials:

1. Cold power-cycle.
2. Program `00_identity` once; reset/run; read back exactly 3500 bytes and
   compare SHA-256.
3. Without another power cycle, program `09_flash_info` once; reset/run; read
   back exactly 6436 bytes and compare SHA-256.
4. Record both commands, both hashes, UART output and every OpenOCD error.
5. On failure, cold power-cycle and restore `00_identity`; stop the series.

Typical failure strings to preserve verbatim:

```text
Invalid ACK (0)
Failed to read memory at 0x40023c10
```

Interpretation:

- three clean trials: “T-13 not reproduced on this board/setup”;
- one or more failures: retain one flash operation per cold boot for this
  setup;
- no result from one board establishes a universal board property. Use a
  second board before relaxing the repository rule.

## 8. If the combined Doom image does not boot

Use the smallest failing layer, in order:

1. `00_identity` flash probe — debugger, flash, clock, UART;
2. `09_flash_info` flash probe — flash geometry and option bytes read-only;
3. RAM `17_keypad` — PCA9538/keypad and I2C input;
4. RAM `24_bus_mix` — OLED/I2C concurrency for 20 frames;
5. combined Doom image — asset region and game runtime.

RAM probe commands:

```sh
cd ../../experiments/sdk11m-probe
make -s PROFILE=ram427 CLOCK=pll168 PROBE=17_keypad -j4
host/run_ram.sh build/ram427-pll168-17_keypad/image.elf
make -s PROFILE=ram427 CLOCK=pll168 PROBE=24_bus_mix -j4
host/run_ram.sh build/ram427-pll168-24_bus_mix/image.elf
```

cLab is not a fallback for this port: it uses a different F407/RAM-only
contract and cannot hold the 436 KiB asset region.
