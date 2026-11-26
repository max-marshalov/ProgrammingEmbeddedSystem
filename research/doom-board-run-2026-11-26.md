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

## RAM-only probe and second recovery attempt

After another operator cold boot, a RAM-only OpenOCD probe wrote and read
`0x12345678` at `0x20004000`; DEV_ID read `0x20016419`. The operator kept the
same USB port. Raw log:
`tmp/manual-run/20261126T173655/02-ram-probe/openocd.log`.

One `00_identity` recovery attempt was then authorized in that power session.
It failed identically:

```text
Error: Invalid ACK (0) in DAP response
Error: Failed to write memory at 0x20004048
Error: error writing to flash at address 0x08000000 at offset 0x00000000
```

Readback remained all `0xFF`, SHA-256
`1d4e08a750e9098dd46c155be977f68c80708ca02f60aa07a76bf14ec1cf10e1`.
Raw logs: `tmp/manual-run/20261126T173655/03-identity-recovery/`.

## Safe-flash recovery result

After a third operator cold boot, one recovery operation used
`experiments/sdk11m-probe/openocd/sdk11m-f427-safe-flash.cfg`. The config runs
the adapter at 100 kHz, clears reset-start/reset-init overrides and disables
the SRAM work area. OpenOCD reported:

```text
Info : clock speed 100 kHz
Warn : no working area available, can't do block memory writes
Warn : couldn't use block writes, falling back to single memory accesses
** Programming Finished **
** Verified OK **
```

Readback of 3500 bytes matched both the image and SHA-256
`9362541283af4d335b8b6aac20055d918f845a3c474f69dc6d2051a0630f9b14`.
A subsequent PC/SP probe showed `pc=0x080005a2`, `sp=0x20030000`. UART,
captured across an OpenOCD reset, printed:

```text
BOOT profile=flash427 clock=pll168 probe=00_identity
BOOT hz=168000000 apb1=42000000 apb2=84000000 fallback=0
PROBE identity
IDCODE=20016419 DEV_ID=00000419 REV_ID=00002001
FLASH_SIZE_KB=2048
UID=003a00313039510a38303439
CLOCK hz=168000000 apb1=42000000 apb2=84000000 fallback=0
RCC CR=03037c83 PLLCFGR=04405419 CFGR=0000940a ACR=00000705
MEM SRAM1 addr=20008000 ok=1
MEM SRAM2 addr=2001c000 ok=1
MEM SRAM3 addr=20020000 ok=1
MEM SRAM3_HI addr=2002e000 ok=1
MEM CCM addr=1000f000 ok=1
DONE_PROBE
DONE code=0
```

The blank OLED is expected for `00_identity`; this probe does not drive the
display. Raw logs:
`tmp/manual-run/20261126T173655/04-identity-safe-recovery/`.

The observed UID `003a00313039510a38303439` differs from the earlier stand
record `003b00293039510a38303439`. Treat this session as a potentially
different physical board; do not assume an old backup or old board-specific
measurement applies.

## Interrupted T-13 and OLED gate

T-13 trial 1 was started, then cancelled at the operator's request before any
result was produced. `program-A.log` ended with:

```text
Error: libusb_handle_events() failed with LIBUSB_ERROR_INTERRUPTED
Error: error while flushing MPSSE queue: -4
```

Those errors are consistent with cancelling OpenOCD during programming, not
with a reproduced T-13 flash failure. No OpenOCD or UART-capture process
remained. Because the operation had started, the board was treated as having
uncertain flash contents.

After another operator cold boot, safe-config `00_identity` recovery again
programmed, verified and read back with the expected hash. The first attempt
to invoke `host/run_ram.sh` directly failed with `Permission denied`; the
script is not executable in this checkout. Running it through `bash` loaded
the RAM `08_oled` image successfully.

`08_oled` reported I2C init 0, OLED init 0, every draw `rc=0`, 94 ms per frame
at 100 kHz, 24 ms at 400 kHz and `DONE code=0`. The operator confirmed the
final readable `LUCH / F427 / I2C OK / 128X64` text on the OLED. Raw logs:
`tmp/manual-run/20261126T173655/06-recovery-oled/`.

## T-13 trial 1 — PASS

After a new operator cold boot, safe-config programmed and verified A
(`00_identity`), read back 3500 bytes with the expected hash, reset/ran it and
captured UART. Without another power cycle, safe-config programmed and
verified B (`09_flash_info`), read back 6436 bytes with the expected hash,
reset/ran it and captured UART.

```text
A: 9362541283af4d335b8b6aac20055d918f845a3c474f69dc6d2051a0630f9b14
B: 24219b1740e875763593fdb15cb2152b68e96bfd64547d0a7ba00a100de79a06
RESULT=PASS
```

`09_flash_info` reported `i2c_init=0`, `oled_init=0`, `oled_flush=0` and
`FLASH_INFO ready hz=168000000 apb1=42000000`. Raw logs:
`tmp/manual-run/20261126T173655/07-t13-trial1/`.

## T-13 trial 2 — PASS

After the next operator cold boot, safe-config A and B both programmed,
verified and read back correctly. Both reset/UART captures completed; B again
reported I2C/OLED init and flush 0 with `FLASH_INFO ready`.

Raw logs: `tmp/manual-run/20261126T173655/08-t13-trial2/`.

## T-13 trial 3 — flash PASS, reset/I2C anomaly observed

After the third operator cold boot, safe-config A and B both programmed,
verified and read back correctly without an intervening power cycle. Thus the
historical second-flash-operation failure was not reproduced in three trials.

The B UART capture contained two boots. The first reported I2C init 0; the
second, after the explicit capture reset, reported:

```text
FLASH_INFO i2c_init=2
FLASH_INFO FAIL code=1
```

This is a runtime/reset/I2C anomaly, not a flash-programming or readback
failure. It must not be hidden by the T-13 PASS result. Raw logs:
`tmp/manual-run/20261126T173655/09-t13-trial3/`.

## T-13 interpretation and next gate

T-13 was not reproduced in 3/3 trials on this board with safe config. Keep the
conservative one-flash-operation-per-cold-boot rule until another board or an
explicit policy change supports relaxing it. Before any further test, perform
a cold boot without flash and require a readable OLED again; investigate the
reset/I2C anomaly if it repeats.

## RAM keypad attempts and operator instructions

RAM `17_keypad` first run passed all 12 keys down/up with trace CRC OK. Hold
and simultaneous-key acceptance were not captured in that run. A repeat
reached `KEYPAD ready` but no key was pressed before the start timeout.

At the operator's request, the exact row/column procedure was written to
`tmp/manual-run/20261126T173655/KEYPAD_INSTRUCTIONS.md`. The following run was
configured to emit an explicit `СТАРТ СЕЙЧАС` notification, but firmware failed
before readiness:

```text
I2C init=2 hz=100000
```

`I2C1_ERR_TIMEOUT` is 2; this run never reached `KEYPAD ready`, so no key
sequence was possible. No flash operation occurred in these RAM attempts.
Raw logs are under `10-keypad/`, `11-keypad-hold-multi/`,
`12-keypad-hold-multi/` and `13-keypad-hold-multi/`.

## Next gate

Cold power-cycle, require readable OLED, then retry keypad once from the clean
boot. Do not treat hold/multi-touch as verified yet.

## Clean keypad retry — hold passed, multi-touch incomplete

After a cold boot and readable OLED, `17_keypad` started with `I2C init=0`.
The operator received explicit start/window/done notifications. `id0` was
held from t=1032 ms to t=3498 ms (2466 ms), satisfying the hold check.

Several two-key masks were observed (`0x003`, `0x005`, `0x009`, `0x201`), but
the required full triple masks `0x007`, `0x209`, `0x111`, `0x244` and `0x888`
were not all captured. Trace CRC is OK and `DONE code=0`; multi-touch
acceptance remains incomplete. Raw logs: `14-keypad-clean/`.

## RAM stage result — bus_mix passed; keypad multi-touch waived

The operator declined another keypad repeat and instructed continuation
without that stage. Therefore all-12 and hold are verified, while full
multi-touch remains unverified by explicit operator decision.

RAM `24_bus_mix` passed after the clean boot:

```text
I2C init=0
OLED init=0
KEYPAD init=0
BUSMIX loops=20 errors=0 cycles=338146646
DONE code=0
```

Trace CRC is OK. Raw logs: `15-bus-mix/`. This clears the RAM I2C/OLED gate;
it does not clear the deferred keypad multi-touch acceptance item.

## Combined Doom flash — slow path stopped and recovered

The first combined Doom operation started at 18:13:54 with
`sdk11m-f427-safe-flash.cfg`. After about nine minutes it had produced only
`** Programming Started **`, so the operator chose to stop rather than wait
for the estimated multi-hour halfword-write path. A cold boot showed a partial
random OLED pattern, confirming that flash contained an incomplete image.

One safe `00_identity` recovery then programmed, verified and read back the
expected 3500-byte image/hash. Raw logs:
`tmp/manual-run/20261126T173655/16-doom-flash/` and `17-doom-recovery/`.

## Safe block-write work area — PASS

The normal 500 kHz config failed while loading OpenOCD's flash algorithm at
`0x20004048`. The original safe config avoided that address by disabling the
work area, but lost block writes. A new config keeps the 100 kHz reset
overrides and places a 0x1000-byte work area at the already exercised SRAM1
address `0x20008000`, with backup disabled.

On `00_identity`, program/verify took 3 s and independent readback 4.85 s;
all 3500 bytes and SHA-256 matched. Raw logs:
`tmp/manual-run/20261126T173655/18-workarea-test/`.

The permanent config is
`experiments/sdk11m-probe/openocd/sdk11m-f427-safe-workarea.cfg`.

## Combined Doom flash — PASS

After another cold boot, one operation programmed and verified the 698158-byte
combined image in 126 s. Independent readback took 214.34 s, matched byte for
byte and produced SHA-256
`18ff8e78fce177428230e75c13c8af5c355a1c2ed76c3e84e3d18565ae331863`.

Raw logs: `tmp/manual-run/20261126T173655/19-doom-flash-fast/`.

`board_capture.py` initially failed before touching the target because it
launched OpenOCD from the capture directory while repository configs use
repo-relative `source` paths, and it overrode the selected config with 500 kHz.
The tool now launches from the repository root and leaves adapter speed to the
config.

## First Doom manual capture — runs, performance acceptance FAIL

The 20-second manual capture produced:

```text
state=1 error=0 frames=57 fps=2.823 flush_ms=97.550 i2c_nack=1
i2c_speed_hz=100000 stage=23
input=5.230 ms render=231.664 ms hud=1.470 ms flush=97.550 ms
last-frame total=348.396 ms
```

The firmware executes and stays in manual state, but 2.823 FPS is below the
10 FPS minimum and 15–24 FPS target. The single NACK caused the documented
fallback to 100 kHz; the measured 97.55 ms flush matches the 100 kHz OLED
baseline. Render is the largest stage at 231.66 ms, so restoring 400 kHz alone
cannot meet acceptance. Raw logs and CCM/DWT dumps:
`tmp/manual-run/20261126T173655/20-manual/`.

The operator has not yet confirmed the OLED image from this capture. Autopilot
map 0 at the minimum 10 FPS needs 333.6 s; at the measured 2.823 FPS a full
walkthrough cannot finish inside the 450 s capture budget. Investigate render
cost and the I2C fallback before treating autopilot as an acceptance test.

## Optimized rebuild — stale compiler, first `-Os` image, fixes

The installed compiler distribution was stale: it was built on 2026-11-25
18:14, before commit `362b9e6` (2026-11-26 18:43) switched the program IR to
`-Os` and added the AEABI helpers. The image flashed above therefore still
used the old `-O0` path. `compiler/dist/linux` was moved aside and
`sh compiler/tools/build-app.sh` rebuilt the distribution; Maven reported
301 tests, 0 failures, 69 skipped and `BUILD SUCCESS`. The new app image
contains six `__aeabi_*` symbols and `FirmwareBuilder` selects `-Os`.

First rebuilt image (before the DWT and bus fixes):

- `examples/doom/build/doom-flash.bin` — 73,664 B (previously 102,080 B)
- `examples/doom/build/doom-combined.bin` — 698,158 B
- SHA-256 `9edffeb3e140533d3ff85bd0c3e672f022281560e6db89855c974b9cd1067536`
- focused gates: render pixel counts 3435/2200/3388/1359, reference diff
  0 bits, QEMU/host frames identical, walkthrough 2 levels in 3336 ticks,
  flash build OK, size OK, flash-image 16/16 tests

One cold power-cycle was used; one safe-work-area operation programmed and
verified this image in 214.43 s, and the readback matched. The failing
captures below belong to this image, not to the later `758dda4b` image.

### First capture on the first `-Os` image — init failure, then 100 kHz

The first manual capture failed before drawing:

```text
state=0 error=2 stage=4 frames=0 fps=0
i2c_speed_hz=100000 i2c_timeout=2 last_i2c_error=3
```

`error=2` means `platform.init()` failed at `peripherals_init`. A second
capture without reflashing succeeded:

```text
state=1 error=0 frames=137 fps=6.808 flush_ms=97.548
i2c_nack=1 i2c_speed_hz=100000 render_cycles=7205199
```

The transient init failure and the NACK had one cause. `wait_cycles` spun on
an ordinary counter; at `-Os` the loop was removed entirely, so the PCA9538
OLED reset produced no delays. Disassembly of `pca9538_reset_oled` in the
`-Os` firmware showed no delay loop and `wait_cycles` was inlined away. At
`-O0` the loop survived with a different cycles-per-iteration cost, which is
why the earlier image initialized. The C reference
`experiments/sdk11m-probe/src/pca9538.c` drives the reset pin 1 ms high,
2 ms low and waits 10 ms after release.

`wait_cycles` now reads `DWT_CYCCNT` and is optimization-proof
(1/2/10 ms = 168,000/336,000/1,680,000 cycles). Disassembly of the final
firmware shows the `0xE0001004` load inside the `pca9538_reset_oled` loop.
Platform init also changed: I2C starts at 100 kHz for the panel reset and
initialization, then rises to 400 kHz; `ssd1306_probe()` sends `0x00`, `0xAF`
and falls back to 100 kHz only if the probe fails. This removes the startup
NACK without giving up the 400 kHz runtime bus.

### Renderer change

`draw_band` now updates the texture column quotient and remainder
incrementally instead of dividing once per pixel. The arithmetic is the same
floor division, and the four reference-camera frames stayed bit-identical
(diff 0 bits). An inlined texture/mask bit read was tried and reverted because
it changed the frames (E1M1 room 2056 vs 2200 pixels, E1M2 room 2244 vs 1359).
A sprite-row incremental variant was also tried and reverted; sprite pixel
counts are 19/60/80, and the host timing change was inside the noise band.

## Second `-Os` flash — `758dda4b…`, acceptance PASS

After the DWT, bus and renderer fixes:

- `examples/doom/build/doom-flash.bin` — 74,912 B
- `examples/doom/build/doom-combined.bin` — 698,158 B
- SHA-256 `758dda4b74dc57aa0e0a1be9ee1c69125533c48112d2c8c23916c1fbbae8065b`
- data+bss 33,508 B
- focused gates: render 3435/2200/3388/1359, reference diff 0 bits,
  QEMU/host identical, walkthrough 3336 ticks, flash build OK, size OK,
  flash-image 16/16 tests; host perf 0.671–0.800 ms/frame was noise

A second cold power-cycle was used; one safe-work-area operation programmed
and verified this image. The wrapper reported 212.44 s for the flash command.
The independent readback matched byte for byte and SHA-256; its duration was
not recorded. The earlier 698,158-byte readback alone took 214.34 s, so
212.44 s is not a program-plus-readback sum.

### Final manual capture — 15.36 FPS at 400 kHz

```text
state=1 error=0 frames=309 elapsed=20.12 s fps=15.36
flush=25.32 ms i2c_speed_hz=400000 i2c_nack=0 i2c_timeout=0 i2c_bus_error=0
input=206,506 cycles hud=10,084 cycles
last frame render=10,966,806 total=16,118,970 cycles
```

Capture: `examples/doom/captures/manual-os3/capture.json`. The 309 frames
average 65.1 ms/frame. The counter block above is the last completed frame,
95.95 ms, not the average; it is 47% above the mean and caught a heavier final
view. The operator confirmed that the OLED showed the Doom frame during this
capture.

15.36 FPS is the average over 20 s with sparse input; the autopilot average is
10.47 FPS. The 10 FPS minimum is met. The 15–24 FPS target is not demonstrated
for sustained two-level gameplay. Flush dropped from 97.55 ms to 25.32 ms.

### Autopilot acceptance

Two autopilot attempts failed before touching the game:

```text
Warning: Could not insert hardware watchpoint 1.
Error: can't add write watchpoint at 0x10008400, target running
```

The GDB script ran `monitor reset run` before `continue`, so the core was
running when GDB tried to insert the diagnostic watchpoint. The autopilot
script now does `monitor reset halt` before setting the watchpoint and then
continues from reset. `tests/test_board_capture.py` (6 tests) passes.

The rebuilt image then completed autopilot map 0:

```text
state=2 error=0 frames=3336 elapsed=318.61 s fps=10.47
route_done=1 completed=2 route_index=436 health=108 ammo=70 keys=4
flush=25.32 ms i2c_speed_hz=400000
i2c_nack=0 i2c_timeout=0 i2c_bus_error=0
cycle_wraps=12
```

Capture: `examples/doom/captures/autopilot-os3/capture.json`.

318.61 s is inside the 450 s budget, so the two-level autopilot acceptance
passes. The 10.47 FPS average includes startup and both level transitions;
the steady-state manual capture is 15.36 FPS. The 12 DWT wraps were accounted
for by the counter-overflow field.

### Review-fix image — manual PASS, autopilot not completed

All gates passed after the review fixes (render/reference/runtime/walkthrough,
doors pinned frame, flash build/size/flash-image, compiler link test). The new
image is firmware 74,928 B, combined 698,158 B, SHA-256
`f9410d053c927394b58a2ffceaf67762b9092c66a1a27a34248e20e0baf035b9`.

A third cold power-cycle was used. The flash command took 124.69 s; the
independent readback matched byte for byte and SHA-256. The wrapper recorded
212.57 s for program, verify and readback.

```text
state=1 error=0 frames=292 elapsed=20.12 s fps=14.51
flush=25.32 ms i2c_speed_hz=400000
i2c_nack=0 i2c_timeout=0 i2c_bus_error=0 stage=23
last frame render=3,827,389 total=9,457,110 cycles
```

Capture: `examples/doom/captures/manual-review/capture.json` (archived as
`research/evidence/2026-11-26/manual-review.capture.json`). The last frame is
56.29 ms; the average is 68.9 ms. 14.51 FPS is below the 15 FPS lower target
on this capture, though above the 10 FPS minimum.

The operator pressed RESET during the first autopilot run, invalidating it.
The board was then handed over, so the rerun and the warm-reset capture were
cancelled. This image has no valid autopilot result.

### Next board session

The board was handed over after the `f9410d05…` manual capture. When it
returns:

1. Autopilot map 0 on `f9410d05…`:
   `python3 tools/board_capture.py --mode autopilot --map 0 --timeout 450
   --out captures/autopilot-review`. Accept `state=2`, `error=0`,
   `route_done=1`, `completed=2` within 450 s.
2. Warm-reset manual capture on the same image:
   `python3 tools/board_capture.py --mode manual --seconds 20
   --out captures/manual-review-warm`. Accept `state=1`, `error=0`, frames
   growing, `i2c_speed_hz=400000`, zero NACK/timeout/bus.
3. Keypad multi-touch remains waived by the operator.

Do not press RESET during a capture: it zeroes the route and invalidates the
run, as happened with the first `f9410d05…` autopilot attempt.
