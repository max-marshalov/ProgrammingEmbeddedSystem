# Doom port status

Date: 2026-11-27
Branch: `perf/doom-qemu-perf`.

## Verified

- M0 compiler probe: structs, nested arrays, static aggregate init, `@addr_of`, `@read_volatile_u32`, QEMU loader.
- M1 asset converter: 436,014 B / 443,386 B budget; 65 textures, 34 flats, 483 sprites, two maps; posts, masks, sector fields, blockmap; 16/16 unit tests; independent M1 review initially FAIL; fixes applied; re-review not run.
- M2 runtime: asset container, map view, fixed point, QEMU/host frame equality; independent M2 review PASS.
- M3 renderer: BSP walls, flats, sky, sprites with per-pixel z-buffer; near-clip fixed with `ratio16`/`interp16`; four-camera wall oracle diff 0/0/0/0 bits (budget is exact); independent M3 re-review PASS. Default 1-bit style is H: 5-level flat tones, contrast 20/16, distance-banded wall shading and a darker back side; legacy style remains behind style bit 16.
- M4: movement, collision, doors, QEMU tape tests. `wall_between` overflow fixed by converting 16.16 deltas to map units before the cross products; `test_m4.sh` now passes movement/combat/door, `test_keys.sh` passes red key + red door.
- M6: stateful radius-16 route for E1M1/E1M2 (202/437 waypoints), doors/lifts/key/exit actions; QEMU `test_walk` and `test_walkthrough` pass 2 levels in 3336 ticks, end `(-311,2337)`; independent M6 re-review not run.
- M5/P1 core (initial M5 review FAIL; P1.8 acceptance and re-review pending): `specials.luch` dispatcher for doors 1/28/31/103/46, lifts 62/88, floor 36, donut 9, scroll 48, sector damage/light/secrets; player z/step/ceiling and floor carry; ammo pools, weapons 1–7, chainsaw, HUD H/A/B groups (health/armor/ammo), keys/secrets; E1M1→E1M2 carry; projectile update for imp/rocket/plasma with wall/monster collision (simplified, no projectile sprites). `test_m4`, `test_keys`, `test_doors`, `test_exit`, `test_render`, `test_reference`, `test_runtime`, `test_determinism`, `test_map`, `test_size`, `test_video`, `test_walk`, `test_walkthrough` green.
- M7: host render 0.243 ms/frame; flash image 102,352 B; assets 436,014 B; data+bss 43,952 B. Video buffer moved to `0x2001C000`, 12 frames (`_ebss=0x2001b31c`).
- Current layout: one `src/main.luch`; `entry_qemu`/`entry_flash` and
  `platform_qemu`/`platform_flash` selected by `--profile`; probes live in
  `src/probes/` and are selected by `--feature probe --feature probe_<name>`.
  `examples/doom/src` — единое дерево модулей; пробники выбираются
  feature-флагами.
- Flash layer builds; combined firmware+assets image is programmed and read back on the connected Type 427 board. On 2026-11-26 the rebuilt `-Os` image (firmware 74,912 B, combined 698,158 B, SHA-256 `758dda4b…`) passed board acceptance: manual capture `captures/manual-os3` gave `state=1 error=0`, 309 frames in 20.12 s = 15.36 FPS with sparse input, flush 25.32 ms, `i2c_speed_hz=400000`, zero NACK/timeout/bus errors; the operator confirmed the Doom frame on the OLED. Autopilot `captures/autopilot-os3` finished map 0 with `state=2 error=0 route_done=1 completed=2` in 318.61 s (budget 450 s), 3336 frames, 10.47 FPS average, 12 DWT wraps. The 10 FPS minimum is met; the 15–24 FPS target is not demonstrated for sustained two-level play.
- QEMU TCG profiling (2026-11-27): deterministic executed guest instruction,
  translation-block, load and store counters now cover four fixed render cameras
  and rendered gameplay. Hoisting flat light/tone and Z-buffer depth
  reduced instructions by 15.13–19.74% on the four cameras and 15.58% on 256
  gameplay frames. Page-batched flat/sky spans then reduced the immediate
  workload by another 6.43–7.86% on cameras, 6.26% on 16 frames and 5.81% on
  256 frames; loads and stores also fell. Reference frames, door golden and the
  complete 3336-frame raw route are bit-identical. These are relative QEMU
  counts, not F427 cycles or board FPS. Report:
  `research/doom-qemu-perf-2026-11-27.md`.

## Open blockers

1. Review remediation is in progress. R1–R4 are done; R5.1–R5.3 and the sprite-map part of R5.4 are done. Remaining should-fix: asset mask alignment, WAD error handling, `route.py` action validation, renderer sprite/scroll performance, R6 test/docs gaps, and R7 P1.8 acceptance probes. Projectile visuals/timings remain simplified. Review verdict is still request changes.
2. Hardware acceptance is clear for `758dda4b…`: 15.36 FPS manual / 10.47 FPS autopilot average, I2C at 400 kHz with zero errors, OLED image confirmed, autopilot finished both levels. Keypad multi-touch remains waived by the operator.
3. Review fixes changed rendering (live sector flats), init staging and the compiler copy helpers. The resulting image `f9410d05…` is flashed and manually accepted: 14.51 FPS, 400 kHz, zero I2C errors. Remaining board work for this image: autopilot map 0 (`state=2`, `error=0`, `route_done=1`, `completed=2` within 450 s) and a warm-reset manual capture (`state=1`, `error=0`). The board was handed over. The later QEMU optimization branch is not flashed; 14.51 FPS remains the latest measured board result.

## Tests

`examples/doom/tests/`: `test_wad.py`, `test_build.py`,
`test_probe.sh`, `test_assets_qemu.sh`, `test_runtime.sh`, `test_render.sh`,
`test_reference.sh`, `test_determinism.sh`, `test_m4.sh`, `test_keys.sh`,
`test_map.sh`, `test_size.sh`, `test_perf.sh`, `test_video.sh`,
`test_doors.sh`, `test_exit.sh`, `test_walk.sh` и `test_walkthrough.sh` — зелёные; walkthrough проходит оба
уровня на радиусе 16.

Focused board-readiness checks on 2026-11-26: `test_flash_build.sh`,
`test_size.sh`, `test_flash_image.py` (16 tests) and `test_board_capture.py`
(6 tests) pass. `test_doors.sh` now also pins the opened-door frame, and the
compiler link-test covers `__aeabi_memcpy/memmove`. The final combined image is 698,158 B; program/verify plus
readback took 212.44 s and the readback SHA-256 matched. Manual capture
measured 309 frames in 20.12 s (15.36 FPS) at 400 kHz; autopilot finished
both levels in 318.61 s.

QEMU acceptance on 2026-11-27: `test_qemu_perf.py` (5 tests), render/reference/runtime,
determinism, doors, HUD, walkthrough, size, flash build and flash-image checks
pass. Four render frames are pinned by exact SHA-256; the profiler checks fresh
reports, schema/symbols, malformed/truncated dumps and short stream limits. The
current unflashed image has firmware 74,976 B, data+bss 33,508 B and combined
size 698,158 B (SHA-256 `338e85e21a27a121184f6fc0ca9ad1fbef4e17eef6fe453803fabc6add38bd44`).

Игровые
сборки идут из `src/main.luch` с `--profile qemu|flash`; пробники — с
`--profile qemu --feature probe --feature probe_<name>`. `test_m4.sh`,
`test_keys.sh`, `test_map.sh`, `test_render.sh` и `test_determinism.sh`
используют feature-выбор: `--feature probe --feature probe_<name>`.

Раскладка и команды: [examples/doom/README.md](../examples/doom/README.md).
