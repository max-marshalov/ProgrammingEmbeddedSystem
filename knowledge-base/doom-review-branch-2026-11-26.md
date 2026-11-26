# Doom branch review: `main...feature/doom-port`

Date: 2026-11-26

Model: `opencode-go/deepseek-v4.1-flash`

Branch: `feature/doom-port`

Base: `main`

Head: `efe1cb5 feat(doom): implement M5 gameplay and HUD`

Scope: 96 files, +14,554/−4.

Verdict: **REQUEST CHANGES**

Review method: 16 reviewer agents, grouped by locality. Each reviewer
read `git diff main...feature/doom-port -- <paths>` and the surrounding
implementation; all 96 files were assigned, no unread areas. No code
was edited during the review.

## Reviewer coverage

| # | Area | Verdict |
|---|------|---------|
| 1 | Docs, specs, task state | request changes |
| 2 | Player | request changes |
| 3 | Tests and runtime | approve with comments |
| 4 | Assets and build | approve with comments |
| 5 | Knowledge base | request changes |
| 6 | Capture pipeline | request changes |
| 7 | Probes | request changes |
| 8 | Host and QEMU runner | approve with comments |
| 9 | WAD and map parser | approve with comments |
| 10 | Render oracle | request changes |
| 11 | Actors and HUD | request changes |
| 12 | Entries and platform | request changes |
| 13 | Specials | request changes |
| 14 | Renderer | request changes |
| 15 | Core data and asset layout | approve with comments |
| 16 | Route, walkthrough, sprites | approve with comments |

## Blocking findings

### 1. Flash profile cannot boot: RCC/I2C/GPIO registers are wrong

- `examples/doom/src/platform_flash.luch:33,40-41` swaps `PLLCFGR`
  (`RCC+0x04`) and `CFGR` (`RCC+0x08`). The PLL word is written to
  `CFGR`, and `CFGR` is written to `PLLCFGR`; SYSCLK stays on HSI, so
  168 MHz and the I2C timing assumptions are never established.
- `platform_flash.luch:51-77` writes START/STOP to `CR2` instead of
  `CR1`, reads `SR1` at the `SR2` address (`+0x18` instead of `+0x14`),
  and treats `AF=1` as success instead of `AF=0`.
- `platform_flash.luch` `init()` always returns `false`;
  `entry_flash.luch:12` calls `fail(2)` and traps. The flash image cannot
  reach the game loop.
- `platform_flash.luch:141` programs `AFRH` for PB10/PB11, but I2C1 is
  on PB8/PB9; both pins remain AF0.
- `platform_flash.luch:143-147` leaves `CR2.FREQ` unset, writes `CCR`
  without the fast-mode bit, writes `TRISE` to `FLTR`, and enables `PE`
  before the timing registers are configured.

The board is unavailable, so this is a static finding, not a hardware
run; the register offsets are nevertheless definitive.

### 2. Renderer does not display live doors/lifts and can overdraw near walls

- `examples/doom/src/render.luch:233-235,241,251,316-337` reads sector
  heights and light from the static `map.sector()` asset. Physics calls
  `map.set_floor/set_ceiling/set_light`, but `fill_column()` and
  `draw_seg()` never see that live state. A door opens for collision and
  remains closed on screen.
- `render.luch:259-312` has no backface cull. Every seg is drawn without
  checking which side faces the camera; farther segs can overwrite nearer
  ones.
- `render.luch:335-336` computes the two-sided middle span as
  `max(ceilings)/min(floors)` (union) instead of
  `min(ceilings)/max(floors)` (opening). On E1M1 line 464 the middle
  texture covers the ceiling.

### 3. Gameplay blockers

- `examples/doom/src/player.luch:110,274-293,325-332` has no weapon
  switching or fallback. When the current weapon's pool reaches zero,
  `fire()` returns `false` permanently even if other ammo pools are full;
  after the chainsaw the player can never return to a gun.
- `player.luch:194-204` does not check clearance through a two-sided
  portal. The player can walk through a gap narrower than 56 units that
  hitscan treats as solid.
- `examples/doom/src/hud.luch:61-70` draws digits in reverse order:
  health 100 renders as `001`, ammo 200 as `002`.
- `examples/doom/src/actors.luch:240-252,329-330` spawns a monster
  projectile at the shooter's center and tests all monsters on the first
  tick without excluding the shooter. Imps and shotgun guys damage
  themselves instead of the player.
- `examples/doom/src/specials.luch:127-150,282-283` implements special
  36 as a raise: `highest_neighbor_floor()` includes the sector's own
  floor, so the target is `own+8`; E1M1 sector 59 rises instead of
  lowering toward the neighbour floor.
- `specials.luch:349-364` marks W1 line 36 used but never checks
  `map.line_used()`; every repeated crossing adds another +8, so the
  floor pumps upward.

### 4. Documented video command is broken

- `examples/doom/tools/capture_video.py:160-161,183-184` defaults to
  `--frames 32` and documents `(1..32)`, but `MAX_FRAMES=16`. The command
  in the README fails with `--frames must be 1..16` unless the caller
  passes `--frames` explicitly. `test_video.sh` passes only because it
  supplies `--frames 8`.
- `capture_frames.py:131` packs the tape as `"<iiIIIiiiI"` while
  `probe_render` reads `style` as `u32` and `focal` as `i32`.
  `--focal -1` raises `struct.error`; `--style -1` silently selects the
  legacy style.

### 5. Render oracle and `test_render` miss the renderer's main class of bug

- `examples/doom/tools/render_reference.py:334-335` renders the
  two-sided middle span as the intersection
  (`min ceilings / max floors`); `examples/doom/src/render.luch:334-336`
  renders the union (`max/min`). Any two-sided middle texture diverges,
  including the known E1M1 line 464 defect.
- `render_reference.py:312` truncates near-clip `u` with `int()` while
  Luch floors the ratio; a clipped seg is shifted by one texel.
- `tests/test_render.py:82`'s bbox assertion is vacuous: any image with
  two different x/y extents passes. The full flats/sky/walls path is
  gated only by popcount.
- `tests/test_reference.py:55-56` allows an 82-bit budget, enough to
  hide an entirely wrong 64-pixel column.

### 6. Documentation does not reproduce from a clean clone

- `examples/doom/README.md` does not explain how to build
  `assets/doom_assets.bin` from `DOOM1.WAD`; the file is gitignored and
  every QEMU test loads it. A fresh clone cannot run the suite.
- The README has no controls/key mapping, although the spec and T-M5
  require one. The code maps bits 0/1/2/3 to up/down/left/right, bit 4 to
  fire, bit 5 to use.
- `tasks/T-20261125-doom-video.md:41-42,59-90` plans 32 frames, the code
  uses 16, and the buffer arithmetic is wrong.
- `tasks/T-20261125-doom-readability.md:3` and
  `tasks/T-20261125-doom-video.md:3` still say `Status: backlog` after
  R1–R5 and the video pipeline were completed.
- `test_size.sh` checks `<160 KiB` instead of the specified 192 KiB SRAM
  +64 KiB CCM, and does not check stack/zone watermarks.

## Should-fix findings

### Player

- `use()` is radius-only: no facing, no front-side check, no line of
  sight; it can trigger lines through walls.
- `fire_line()` has no range or side check.
- Unknown pickup codes (5, BFG) are consumed with no effect.
- Armor bonus leaves `ARMOR_CLASS=0`, so later damage is not absorbed.
- Axis-separated diagonal movement can step 48 units per tick.
- `point_seg_dist2` overflows i32 on large coordinates.
- `can_stand_at` never checks the 24-unit step.
- `RADIUS_NOW` and a dead `health` survive a level transition.
- The 56-unit opening boundary is inconsistent between `line_solid`,
  `blocked`, and hitscan.
- `sector_at` falls back to sector 0 on a miss.

### Actors

- `wall_near()` receives 16.16 coordinates and overflows i32.
- A rocket hitting a wall does not damage nearby monsters.
- Barrels do not damage the player or chain to other barrels.
- No accessors or sprites exist for projectiles.
- Chainsaw range is 1024, not Doom's short melee range.
- Unknown items disappear as ammo code 5.

### Specials

- `46` is also triggered by `use`; it must be fire-only.
- `plat_tag`/`donut_tag` do not guard tag 0 and can affect every sector.
- `segment_cross` misses a segment that lands exactly on the line.
- `CROSS_LINES`/`SCROLL_LINES` have a fixed capacity of 32 and no bounds
  check.
- Door closing checks only the player's center, not the full radius.
- A plat and a floor can drive the same sector simultaneously.
- Blink 0 selects light 0 instead of the neighbour minimum.

### Renderer

- `set_camera()` and `set_view_z()` duplicate the BSP lookup and quantize
  differently.
- Sprite post lookup is O(n²) per frame.
- Sprites are always fullbright.
- Scroll special 48 is not applied.
- `fill_column()` redraws columns for every seg.

### Core data and assets

- `sprite_ids.luch:40-78` leaves kinds 8, 35, 48, and 2028 unmapped;
  17 things are invisible or dead, and backpacks are unpickable.
- `map.luch:114` truncates a u16 line tag to u8.
- `asset.luch:140-144` assumes the mask immediately follows the texture
  data; `build.py` 4-aligns the mask blob.
- `map.select()` commits the BSP view before validating the blockmap.
- u32 wraparound can bypass `TOTAL` checks.
- Payload readers do not guard absolute offsets.

### Tools and tests

- `tools/gen_sprites.py:14-22` maps thing 2003 to `MISL` (rocket
  explosion frame) instead of `LAUN`; thing 10 maps to `COLU` instead of
  `PLAYW0`; corpse sprites 12/15 are swapped; kinds 8/35/48/2028 are
  still missing.
- `tools/route.py:684-709,790` fallback USE points do not check front
  side/range, and `validate()` does not assert that USE/FIRE/EXIT points
  are executable.
- `tools/map.py:159-207` raises `struct.error` instead of `WadError` on
  ragged lumps; zero-count ssectors defeat contiguity checks; seg side
  is not checked against sidedef presence; blockmap validation only
  checks `len>=8`; sector light is not range-checked before u8 packing.
- `tests/test_determinism.sh:28` passes on two blank frames.
- `test_size.sh:15` does not detect firmware/asset overlap.
- `test_video.sh` checks `_ebss` on a binary that capture never executes.
- `test_perf.sh` has no performance threshold.
- `test_walk` and `test_walkthrough` duplicate the same QEMU run with
  180 s/240 s timeouts.
- Several tests use predictable `$$` temp dirs and `rm -rf`.
- `tests/test_build.py:18` skips WAD-independent tests when the WAD is
  absent.
- `tools/textures.py:108-109` silently drops a truncated post.
- `test_assets_qemu.sh` checks the committed binary, not a fresh build.

### Probes, host runner, docs

- `probe_door.luch:16-18` reuses `i` after `sector_count()`, so it runs
  15 ticks instead of 100.
- `probe_exit.luch` is not built or run by any test.
- `probe_key.luch:17-19` proves only +2 units of door motion.
- `host/render_bench.c:21` uses `atoi` without an upper bound.
- `compiler/runtime/tests/qemu_probe.py:158-169` does not dump state on
  `--error/--expect` mismatch, so diagnostics can mask a mismatch.
- `knowledge-base/doom-status.md` claims M1 PASS while
  `doom-review-M1.md` is FAIL; lists M5 as verified while M5 review is
  FAIL and P1.8 is open; claims M6 verified although M6 review is FAIL.
- `doom-m6-route.md:38-39` says `use()=96`; the code uses 64.
- `doom-architecture.md:37` puts an address (`0x080C0000`) in the size
  column of the memory map; `:91,94` still describes `viewx=128/viewy=20`
  and the old 4-level/Atkinson path.

## Verified

- E1M1/E1M2 route at radius 16 is legal: 202/437 points, max leg 32,
  key before red doors, door re-open on return; `test_walk` completes
  both levels in 3338 ticks, end `(-311,2337)`.
- Door/lift timing, key bits, sector damage values, and exit 11 broadly
  match Chocolate Doom.
- WAD/asset container layout, record sizes, table offsets, and bit order
  match the runtime; targeted `test_build.py` 9/9.
- `qemu_probe.py` is fail-closed: a failed QEMU run cannot report
  success. No shell injection was found in the capture tools.
- Python unittest 16/16; byte-identical asset rebuilds; 436,014 B
  assets.

## Test note

The full suite was not rerun for this review. The green tests do not
cover the blocking findings above: the flash profile is not compiled or
run, the renderer tests use the same wrong middle-span rule as the
oracle, and the walkthrough passes with a static map.

## Merge gate

Do not merge until the blocking groups are fixed and re-reviewed:

1. flash RCC/I2C/GPIO initialization;
2. live sector heights/light in the renderer and backface culling;
3. weapon fallback, portal clearance, HUD digit order, projectile
   self-hit, special 36;
4. capture default frames and tape signedness;
5. render-oracle middle span/near clip, plus a non-vacuous render test;
6. asset build/controls documentation and stale status claims.

P1.8 dedicated probe/test acceptance remains open.
