# Doom QEMU video capture

How the Doom port records 128x64 1-bit frames from QEMU and turns them into
GIF/MP4. Two modes share the same frame format and encoder.

## Frame format

- 128x64, 1 bit per pixel, 8 vertical pages of 128 bytes: `byte = page*128 + x`,
  bit `y & 7` of that byte is pixel `(x, y)`.
- QEMU framebuffer: `0x10008000`, 1024 bytes.
- Gray conversion: bit 0 -> black, bit 1 -> white; ffmpeg scales with
  nearest-neighbour (`scale=...:flags=neighbor`).

## Short clips: `probe_video` + `capture_video.py`

`probe_video` records up to 12 frames in SRAM at `0x2001C000` and writes the
frame count to `0x10008410`. `capture_video.py` compiles the probe, runs one
QEMU, dumps the buffer after `state=2`, and encodes GIF/MP4.

```bash
cd examples/doom
python3 tools/capture_video.py --scene e1m1-spawn --format both
```

Use this for 1-2 second clips. The buffer must stay below `_ebss`; the tool
checks the ELF.

## Full walkthrough: `probe_stream` + `capture_stream.py`

The full E1M1 -> E1M2 route is 3336 ticks (222 s at 15 Hz), so 3336 frames
would need 3.4 MB. Do not enlarge the SRAM buffer.

`probe_stream` instead renders one frame per tick, draws the HUD, and writes
the frame counter to `0x10008410`. `capture_stream.py` starts QEMU with `-S`,
attaches gdb, sets a hardware watchpoint on the counter, and after each stop
reads `0x10008000:1024`, then continues. The target is paused while gdb reads,
so the framebuffer cannot be overwritten.

```bash
cd examples/doom
python3 tools/capture_stream.py --frames 3336 --format mp4
```

- `--frames` must match the route (3336; probe fails after 4000).
- `--fps 15`, `--scale 4` -> 512x256 MP4.
- `--format both` also writes GIF (large; prefer MP4 for the full run).
- `--keep-raw` keeps the 128x64 gray stream.
- Output: `captures/full-walkthrough.mp4` (gitignored).

The probe transitions with `player.next_level(1)`, reinitializes actors and the
renderer, and keeps the frame counter across the level boundary.

## Verification

- `tests/test_stream.sh`: 8 frames, gdb path, ffprobe `512,256,8`.
- `tests/test_video.sh`: short-clip buffer/`_ebss` contract.
- Full run must report 3336 frames; check `ffprobe` and the final position
  from `test_walk.sh` (`(-311,2337)`).

## Failure modes

- QEMU state 4 / `0xFFFFFFFF` counter: probe reported a render or route error.
- Counter jump: gdb missed a watchpoint; do not use the capture.
- Software watchpoint: gdb single-steps every instruction; require hardware
  watchpoints (`set can-use-hw-watchpoints 1`).
- `gdb` without ARM support: use a multiarch gdb and pass `--gdb`.
