# Doom branch review #2: `main...feature/doom-port`

Date: 2026-11-26

Model: `opencode-go/deepseek-v4.1-flash`

Branch: `feature/doom-port`

Base: `main`

Head: `238d571c9c96cc7a58fa735ac43985c443452acf` (`docs(doom): record tag and blockmap fixes`)

Scope: 100 files, +15,531/−4.

Verdict: **REQUEST CHANGES** (at the reviewed head)

## Remediation status (2026-11-26)

After the review:

- HUD digit order fixed in `5b31bfe`.
- Flash keypad scan, PB8/PB9 GPIO masks and I2C fail-closed input fixed in
  `dc6417e`.
- Oracle near-clipping and the reference budget fixed in `13d5660`;
  all four cameras now match bit-for-bit.
- Status/architecture docs and the asset-rebuild instruction corrected in
  `ab955d4`.
- Player armor/overflow/sector checks and actor barrel/rocket/lost-soul
  behavior fixed in `a76f380`.
- Sprite FOV and thing 48 mapping fixed in `0946bdd`; route `--check`
  fixed in `9b72ecf`; test false-passes tightened in `ff94666`.
- Endpoint walk triggers fixed in `aff45e7`; measured sizes refreshed in
  `f0994d3`.
- Capture-tool gaps, mask alignment, WAD record validation and route
  action-point checks fixed in `25c7d68` and `6c58b71`.

Still open: P1.8 acceptance probes, asset mask-offset/WAD error handling,
route action validation, and the final re-review. The verdict remains
request changes until those are closed.

This is the second full review of the branch. Review #1
(`knowledge-base/doom-review-branch-2026-11-26.md`) was performed at
`efe1cb5`. Between reviews the branch gained the flash, renderer, weapon,
projectile, capture and sprite-mapping fixes described in
`tasks/T-20261126-doom-review-remediation.md`.

Review method: 16 reviewer agents, grouped by locality. Every agent ran
`git diff main...feature/doom-port -- <assigned paths>` and read the
surrounding implementation. All 100 files were assigned; no file was left
unread. No code was edited during the review. Targeted checks were run;
the full suite was not rerun as one command.

## Reviewer coverage

| # | Area | Assigned paths | Verdict |
|---|------|----------------|---------|
| 1 | Docs surface | `README.md`, `TASKS.md`, `examples/doom/.gitignore`, `examples/doom/README.md` | request changes |
| 2 | Session/prompt archive | `agent-memory/sessions/2026-11-25-doom-port-baseline/*`, `prompts/2026-11-25/*` | approve with comments |
| 3 | Specs and task prose | `specs/2026-11-25-doom-{cfg-layout,port}.md`, `tasks/T-20261125-doom-{m5,readability,video}.md` | approve with comments |
| 4 | Remediation gate | `tasks/T-20261126-doom-review-remediation.md`, `tasks/T-20261125-doom-port.md`, review #1 | request changes |
| 5 | Knowledge port docs | `knowledge-base/doom-{status,architecture,port-research,port-target-baseline}.md`, reviews M1–M6 | request changes |
| 6 | Knowledge route/readability | `doom-m6-route.md`, `doom-128x64-readability/*` | approve with comments |
| 7 | QEMU and host | `compiler/runtime/tests/qemu_probe.py`, `host/harness.c`, `host/render_bench.c`, `src/host*.luch` | approve with comments |
| 8 | Core data | `src/asset.luch`, `fixed.luch`, `sprite_ids.luch`, `map.luch`, `debug.luch` | approve with comments |
| 9 | Renderer | `src/render.luch`, render/walls probes, oracle, render/reference tests | approve with comments |
| 10 | Player and HUD | `src/player.luch`, `src/hud.luch`, `test_m4.sh`, `test_keys.sh` | request changes |
| 11 | Actors and specials | `src/actors.luch`, `src/specials.luch`, actor/door/key probes | approve with comments |
| 12 | Entries and platform | `src/main.luch`, `entry_*`, `platform_*`, dispatch, M0 probe | request changes |
| 13 | Route and walkthrough | `src/route.luch`, `autopilot.luch`, `tools/route.py`, `gen_sprites.py`, walk/map tests | approve with comments |
| 14 | Asset tools | `tools/{build,map,textures,wad}.py`, `test_build.py`, `test_wad.py`, asset QEMU test | approve with comments |
| 15 | Capture and probes | capture tools, readability lab, video/render/assets/blockmap probes, video test | approve with comments |
| 16 | Remaining probes/tests | exit/map/player/walk probes, perf/probe/determinism/runtime/size/doors/exit tests | approve with comments |

## Blocking findings

### B1. Onboarding is broken: the asset binary is gitignored but documented as present

`examples/doom/README.md:35-36` says `assets/doom_assets.bin` "already lies in
the repository". It does not: `examples/doom/.gitignore:1` ignores it and
`git ls-files examples/doom/assets/` is empty. Every QEMU test loads that file,
so a clean clone cannot run the suite. The next sentence already contains the
correct rebuild command; remove "already lies in the repository" and state that
`DOOM1.WAD` is mandatory.

### B2. HUD digits are still reversed

`examples/doom/src/hud.luch:61-67` places digit `d` at `x + d * 6`, so the
most significant digit is drawn rightmost: health 100 renders as `001`, ammo
200 as `002`. This is unchanged since `f844bf3`; the R3 commits did not touch
`hud.luch`. Fix with `x + (digits - 1 - d) * 6` and test 1/10/100/200/999.

### B3. Flash platform is still not boot-safe

`examples/doom/src/platform_flash.luch`:

- `:174-175` uses mask `0x0300` for `OSPEEDR` and `PUPDR`. Those registers are
  2 bits/pin: PB8 is bits 16-17 and PB9 bits 18-19. `0x0300` programs pin 4
  instead, leaving the I2C pins at reset speed/no-pull. At 400 kHz this is a
  signal-integrity fault.
- `:214-236` `scan()` returns `0` on every I2C failure and `input()` maps
  `~0 & 0x7F` to all six buttons. A detached keypad or a transient NACK drives
  the player forward while firing/using. Fail closed instead (return no buttons
  and set an error).
- `:60-77` `i2c_clear_flags()` only reads SR1/SR2. It never writes AF=0, so one
  NACK leaves AF set and every later `i2c_wait_flag()` fails immediately.
- `:124-126,160-162` `ssd1306_init()` writes PCA `0x03 = 0xEF`, then
  `keypad_init()` writes `0x03 = 0x00`; the second write unconditionally
  clobbers the first. One owner with read-modify-write is required.
- `:160-162,224-236` keypad direction is written as `0xF0` (low nibble
  outputs) while `input()` reads bits 0-5 as active-low inputs. The low four
  bits read latch state, not buttons.

The clock/PLL, CR1 START/STOP, SR1/SR2 and SSD1306 control-byte fixes from R1
are correct; the remaining register-level defects above keep the flash profile
out of the merge gate. The board is unavailable, so this is a static finding,
not a board-observed one.

### B4. Status/review truth is still stale

`knowledge-base/doom-status.md`:

- `:9` claims an independent M1 PASS while `doom-review-M1.md:7` is FAIL with
  re-review still open.
- `:13` claims M6 verified while `doom-review-M6.md:5` is FAIL and no
  superseding review exists.
- `:14` presents M5/P1 as verified while `doom-review-M5.md:5` is FAIL and
  `tasks/T-20261125-doom-m5.md:3` still has P1.8 acceptance pending.
- `:17` lists `Line.tag` u16 and `map.select` ordering as remaining; both are
  fixed in code (`map.luch:28`, `map.luch:64-66`) and by `238d571`.

`knowledge-base/doom-architecture.md`:

- `:36-40` puts address `0x080C0000` in the flash-asset **size** column and
  labels target SRAM as "128 KiB", mixing the QEMU `netduinoplus2` size with
  the 192 KiB SRAM + 64 KiB CCM target.
- `:90-95` still describes `viewx=128, viewy=20, viewz=41` and a 4-level
  Atkinson runtime. Current code uses `CENTER_X=64`, `CENTER_Y=32`, dynamic
  `VIEWZ=floor+41`, 5-level flats, contrast 20/16, depth-banded walls and a
  backface cull.

The docs are a merge contract; these are not cosmetic.

### B5. The oracle test still permits a wrong frame

`examples/doom/tests/test_reference.py:55-56` keeps `ok = diff <= 82`
(1% of 8192 pixels). A fully wrong 64-pixel column still passes. The oracle
also truncates near-clip `u` with `int()` while `render.luch:294-305` floors
through `ratio16`/`interp16`; instrumentation shows 18/38/36/34 near-clipped
segs at the four cameras and a 1-texel `u` error. Tighten the budget after
porting integer clipping, and assert both frames are non-empty.

### B6. Remediation plan claims "done" without evidence and pins a moving target

`tasks/T-20261126-doom-review-remediation.md`:

- `:3` claims R1-R4 done and R5.1-R5.3 done while every R0/R1-R8 checkbox is
  still `[ ]`; R0 is missing from the status line entirely.
- The baseline is `06fc589` in `:39`, but review #1 is at `efe1cb5`; the
  delta is unexplained.
- Tick/perf/end-position numbers disagree: remediation says 3338 ticks,
  `(-311,2337)`, 0.441 ms; T-port says 3788, `(-308,2338)`, 0.383 ms. The
  acceptance `:380` pins exactly 3338 while the plan itself says special 36
  will change route/waits.
- P9 (unify the 56-unit opening boundary between `line_solid`, `blocked` and
  hitscan) is silently dropped.
- R4 leaves the frame default and tape signedness as "or" decisions.
- R6 compresses the docs findings into a phrase, so individual false claims
  can be "closed" without being fixed.
- Acceptance checks 192 KiB SRAM + 64 KiB CCM but not the 2 MiB flash,
  manifest counts, full 128x64 frame or changelog-per-deviation from T-port
  AC1/AC5/AC6/AC7.
- R5.4/R6 bundle many items into one commit despite the plan's own
  one-item-one-commit rule.

### B7. Video and spec prose contradict the code

`tasks/T-20261125-doom-video.md:41-42` still says 32 frames and "2.1 s",
while code uses 12 frames and 0.8 s at 15 fps; `:59-63,:73-74,:84,:90` repeat
32. `README.md:170` says `--frames 1..16`, but the tool accepts 1..12.
`TASKS.md:90` repeats "32 frames". `tasks/T-20261125-doom-video.md:3` and
`tasks/T-20261125-doom-readability.md:3` remain `Status: backlog` after both
tasks shipped.

`specs/2026-11-25-doom-cfg-layout.md:125` says 12 probes; there are 13.
`:93-96` maps M3-M6 to a different split than `doom-status.md`.

### B8. README test/controls pointers are wrong

`examples/doom/README.md:94` names `test_reference.py`; the runnable script is
`test_reference.sh`. `:98` lists `src/specials.luch` as a test. `:84-87`
shows `COMPILER=../../compiler/...`, which is wrong from `tests/`
(`../../../compiler/...` is correct). `:53` says "bit 1/2/4" for tape actions
but the code uses mask values 1/2/4 (bits 0/1/2). `:137` says variants A-G;
the lab defines A-H. The controls section documents logical buttons only,
not the flash bit numbers or the 3x4 keypad wiring.

`tools/route.py` defines `--check` but never reads it; the documented command
rewrites `src/route.luch`. `README.md:110` calls it a check.

## Should-fix findings

### Player and HUD

- Armor bonus leaves `ARMOR_CLASS=0` (`player.luch:381`), so the points never
  absorb; blue armor is downgraded to green on a green pickup (`:379`).
- `point_seg_dist2()` (`player.luch:197-207`) can overflow i32 in
  `t*dx/len2`; use i64 or shift first.
- `sector_at()` aliases a miss to sector 0 (`:183,188,194,298`);
  `can_stand()` returns true for `sec >= sector_count`. Use a sentinel.
- `can_stand_at()` passes the target floor as the old floor, making the
  24-unit step check vacuous (`:433-436`). X and Y are validated separately
  (`:316-326`), allowing 48 units of climb and corner cutting.
- `next_level()` carries 0 HP; `spawn()` never resets `RADIUS_NOW`.
- `trace_clear()` samples every ~8 units and misses walls between samples;
  use exact segment intersection. Use/LOS traces to `line_mid`, not the
  closest point (`:412,429,454,469`).
- `switch_weapon()` has no caller; no input bit or probe covers manual
  switching. Chainsaw still uses a 1024-unit hitscan (`actors.luch`), not
  melee range. `use()` chooses the first in-range line, not the nearest.
- `test_m4.sh`/`test_keys.sh` cover only happy paths: no wall/step/portal,
  no fallback/switch/armor/absorption/unknown pickup, no HUD digit order, no
  next-level carry.

### Renderer and oracle

- Sprite scale uses constant 52 while walls use configurable `FOCAL`
  (`render.luch:386`); non-default FOV variants mis-size and mis-anchor
  sprites.
- Oracle near-clip does not model `ratio16`/`interp16`; the 82-bit budget
  hides the difference. `test_render.py` packs only 5 tape words, relying on
  zero-filled words for style/focal; no non-default style/FOV camera.
- Dead code: `let y=0; if cy<0 {y=0}` (`render.luch:240`), unused `floor`
  parameter (`:158`), `if true` (`:403`).
- `test_render.sh` still uses a predictable `$$` temp dir with `rm -rf`.

### Actors and specials

- Rocket wall impact calls only player damage, not `splash()` at the impact
  point (`actors.luch:250-290`); monsters/barrels beside the wall are spared.
- Barrels explode at any damage instead of decrementing 20 HP, and chained
  explosions overwrite one `BARREL_X/Y` slot (`actors.luch:136-158`).
- Lost soul thing 3006 returns 50 HP instead of 100; kinds 68/71/66 return 1
  (`actors.luch:105-117`).
- Door close checks only `i == psector`, not the player circle or monsters in
  the opening (`specials.luch:419-435`).
- `segment_cross()` uses strict inequalities, missing endpoint-exact walk
  triggers (`specials.luch:50-57`).
- `probe_key` proves only ~2 units of motion; `probe_actors` has no
  projectile/splash/barrel coverage.

### Route, autopilot and sprites

- Thing kind 48 (tech pillar) is still unmapped in `tools/gen_sprites.py`;
  four shipped pillars (2 on each map) are invisible. Add `48: "ELEC"` and
  regenerate `sprite_ids.luch`.
- `autopilot.luch:38-55` ignores `use_line`/`fire_line` return values and
  always advances. E1M2 point 233 (USE red door 527) sits at 60/64 from the
  segment, while the arrival box allows ~11 units of undershoot; worst case
  ~71 > 64. Retry USE/FIRE/EXIT until true, but keep ACT_CROSS advancing
  unconditionally.
- `route.py validate()` checks legs, not action executability: no range,
  side or LOS assertion, no key possession check. The action fallback accepts
  any non-gate sector, including the back side.
- `find_sector()` computes `(x << 16) - n.x` while node coordinates are map
  units (`route.py:126-127`); the BSP walk is wrong and only the linear scan
  saves it, making regeneration slow (>60 s).
- `route.py --check` is a no-op; `key_index()` is a dead stub; shipped routes
  have no ACT_FIRE, so `fire_line` is untested. `test_walk` and
  `test_walkthrough` duplicate the same QEMU run with 180/240 s timeouts.

### Capture and tools

- `readability_lab.py --scale 1` writes `{scene}.png` but HTML links
  `{scene}-1x.png`; validate scale and match the written name.
- `capture_video.py --start-tick` is packed without validation; negative
  values raise `struct.error` after compile. `ffmpeg` is checked only after
  compile + QEMU. `test_video.sh` calls bare `ffprobe`/`llvm-nm` despite
  parameterized tools.
- `VIDEO_BASE`/`MAX_FRAMES` are duplicated in probe, tool and test; the test
  checks only `_ebss < base`, not buffer top vs `_estack`.
- `capture_frames.py`/`capture_video.py`/`readability_lab.py` use predictable
  `$$` temp dirs in tests.

### Asset/build/core data

- `build.py:237` 4-aligns mask blobs while `asset.luch:140-144` assumes tight
  packing. Shipped masked textures happen to be aligned; add an explicit
  mask offset or assert contiguity, and test it.
- `map.py:148-204` raises raw `struct.error` on ragged lumps; `light`/`special`
  >255 pass validation and fail later in `pack_sectors`; segmented `side` is
  not checked against sidedef presence; blockmap validation is only `len>=8`.
- `textures.py:103-109` silently accepts truncated/unterminated picture
  columns instead of raising `WadError`.
- `test_build.py:18` skips the WAD-independent picture test when the WAD is
  absent; `test_assets_qemu.sh` tests a stale binary, never a fresh build.
- Asset report sums to 416,838 B vs 436,014 B total; mask/table/padding bytes
  are not itemized and the manifest has no `mask_offset`.
- `asset.luch`/`map.luch` `TOTAL` checks can wrap on corrupt u32 offsets;
  `i16_at` lacks a bound check; eight of nine lump ranges are unvalidated.
- `sprite_ids.luch` has unused `import asset`; `map.luch`/`asset.luch` have
  dead `u32_at`/`map_data_offset` helpers; blockmap truncation returns 0.

### QEMU/host

- `qemu_probe.py:161-168` raises before dumping on `--error`/`--expect`
  mismatch, exactly when the frame is needed; fault diagnostics can raise and
  mask the real assertion; numeric `--load/--expect/--dump` errors traceback
  instead of `parser.error`.
- `host/harness.c:53-58` writes `frame.bin` even when `luch_run()` fails.
- `render_bench.c` silently accepts extra args; `test_perf.sh` has no
  threshold, so a renderer regression passes.

### Tests

- `test_size.sh:13-16` checks `fs + a < 2 MiB`, not
  `0x08040000 + a <= 0x08200000`; ~176 KiB of asset overflow past flash end
  would pass.
- `test_exit.sh` has no back-side/far negative case; `test_doors.sh` accepts
  +16 units of motion although a walkable opening needs 56.
- `test_determinism.sh:27-29` still accepts a nearly blank frame (`any(a)`).
- `test_walkthrough.sh` duplicates `test_walk.sh`; `test_map.sh` and others
  use predictable `$$` temp dirs; `test_size.sh` calls bare `llvm-size`.

### Docs, archive and plan prose

- `knowledge-base/doom-m6-route.md:38-39` still says legacy `use()` is 96;
  code is 64. `:30-31` says L777 opens one sector; WAD has tag-12 sectors 124
  and 129. `:4-6` cites `/tmp/doom-refs` without URL/commit/date.
- Readability findings: doom-nano HUD is an 8 px strip with 6 px font (not
  "6-pixel HUD"); Pixel Parmesan warns against dithering texture, not for it;
  sources lack commit pins; "15 FPS" is a budget, not a measurement.
- `agent-memory/.../summary.md:11` cites one archived prompt while five were
  added that day; historical snapshot needs a scope header.
- `specs/2026-11-25-doom-cfg-layout.md:126-129` omits `test_doors.sh`,
  `test_exit.sh`, `test_video.sh`.
- T-port still says `Status: backlog` and leaves P0/M6 DoD boxes unchecked
  while its own text says P0/M6 is done.

## Verified good

- `test_m4.sh`, `test_keys.sh`, `test_doors.sh`, `test_exit.sh` and
  `test_walk.sh` pass at this head; walk is 2 levels, 3336 ticks, end
  `(-311,2337)`.
- `test_perf.sh` measured 0.243 ms/frame on the host; this is not a target
  cycle estimate and the test has no threshold.
- Route is 202 E1M1 / 437 E1M2 points, max leg 32 units, radius 16,
  clearance 22; E1M2 key ordering and red-door use are legal in the shipped
  route.
- `Line.tag` is full u16; `map.select()` validates the blockmap before
  publishing `VIEW`.
- Live sector heights/light, backface culling, two-sided middle span and
  z-buffer discipline are present; the renderer/oracle agree on all
  unclipped paths at the four cameras.
- QEMU probe is fail-closed on state/error mismatches; host/QEMU frame
  addresses and CCM layout agree.
- WAD build is deterministic at 436,014 B; 9/9 build tests and 16/16 Python
  unit tests pass.
- Video buffer at `0x2001C000` / 12 frames fits after `_ebss=0x2001b01c`;
  `test_video.sh` passes with a 512x256x8 GIF.
- All 16 review groups and 100 files were covered; no unread assigned file.

## Merge gate

Do not merge until:

1. B1-B8 are fixed or explicitly accepted with a written rationale.
2. The status, architecture and remediation documents match the code and
   review verdicts.
3. The flash profile is either statically verified end-to-end or explicitly
   declared hardware-blocked; the OSPEEDR/PUPDR, fail-open input and AF/PCA
   defects must not be waived silently.
4. HUD digits and the oracle budget are fixed and covered by a test.
5. The full QEMU suite is rerun after the fixes and a third review is
   performed on the resulting head.

No push or PR was made during this review.

## Targeted re-review (2026-11-26)

Four reviewers re-checked the remediation slices at `abf4394`:

- Renderer/oracle: **approve**. Live heights/light, backface cull, middle span,
  0-bit oracle budget, sprite FOV and thing 48 verify. Two latent P2 oracle
  inequivalences remain (near-clip u interpolation and the clipped-endpoint
  column); neither manifests at the shipped cameras.
- Flash: request changes, then fixed. `i2c_clear_flags()` now writes SR1 to
  clear AF; `i2c_read_byte()` returns `0xFFFFFFFF` on timeout and the keypad
  scan fails closed. `test_flash_build.sh` pins the PLL/I2C registers and
  `luch_main`.
- Docs/capture: request changes, then fixed. README route regeneration,
  0.8 s video duration, action masks, test names, A–H variants and target SRAM
  size corrected; WAD sector/seg validation added.
- Gameplay: request changes. Fixed melee range, projectile spawn offset,
  rocket wall splash, decoration HP, special 36 target, and route-action
  retry. Still open: manual weapon switching, barrel chain accumulation,
  door-close circle/monster check, and dedicated tests for these paths.

The full remediation verdict remains **request changes** until P1.8 acceptance
and the gameplay items above are closed.
