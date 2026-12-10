# R-DOOM-3: First-person weapon display for the Doom port

## Problem

R-DOOM-1 renders the world and a HUD but no first-person weapon. Without it the
player cannot tell which weapon is selected or that a shot was fired. The
port must show the weapon, animate idle/fire/raise/lower states and give
visible firing feedback on a 128×64 1-bit display, without changing gameplay
or determinism.

## Goals

- Draw the five weapons reachable in E1M1/E1M2 (pistol, shotgun, chaingun,
  rocket launcher, chainsaw) and their muzzle flashes.
- Animate READY, FIRE, LOWER and RAISE; add movement bob and refire.
- Provide firing feedback: solid flash sprite and a short light boost.
- Keep gameplay untouched: the weapon module reads player events, never calls
  `player.*`, and does not gate `fire()`.
- Keep fixed-camera frames bit-identical: `weapon.draw()` is a no-op in NONE.
- No new assets and no changes to `assets/doom_assets.bin`.

## Non-goals

- Plasma rifle and BFG (thing types 2004/2006 are absent from E1M1/E1M2).
- Vanilla 35 Hz tic timing; durations are expressed in 15 Hz frames.
- Pixel-exact vanilla psprite scaling; a 2/5 stencil is an intentional
  deviation.
- Weapon switching input; raise/lower only follows automatic pickup changes.
- Lighting the weapon sprite itself; the light boost affects walls/flats only.

## Design

### Module graph

`render -> weapon -> {asset, platform, weapon_ids}`. `weapon` does not import
`player`, `render` or `hud`. `render.adjust_light()` adds
`weapon.extra_light() * 16`; with no flash the value is 0 and frames are
unchanged.

### State machine

States: `NONE=0`, `READY=1`, `FIRE=2`, `LOWER=3`, `RAISE=4`.
`tick(cur_id, moving, attempt, alive)`:
first call sets `W_VIS_ID=cur_id` and READY; an id change starts LOWER; death
or an unsupported id (0/5/6) sets NONE. `attempt` is the input edge, not the
result of `player.fire()`. READY starts FIRE on press (auto weapons also while
held); FIRE sets refire on attempt and restarts for auto weapons when the step
list ends. Rocket keeps a latch so holding fire does not auto-fire.
LOWER/RAISE move `W_SY` from 32 to 128 and back in six increments of 16 Doom
units (seven positions, one frame each).

### Frame tables

| id | weapon | READY | FIRE steps (frame:frames) |
|---|---|---|---|
| 1 | pistol | PISGA | A2, B3, C2, B2 |
| 2 | shotgun | SHTGA | A1, A3, B2, C2, D2, C2, B2, A1, A3 |
| 3 | chaingun | CHGGA | A1, B1 (loop while held) |
| 4 | rocket | MISGA | B3, B1, B5 |
| 7 | chainsaw | SAWGC/D | A2, B2 (loop while held) |

Flash pools: pistol `PISF A 3, light 1`; shotgun `SHTF A 2 light 1,
SHTF B 2 light 2`; chaingun `CHGF A 1 light 1, CHGF B 1 light 2`; rocket
`MISF A 3 light 1, MISF B/C/D 2 light 2`; chainsaw none. Light values are
Doom light segments (16/255 each).

### Placement and rasterization

For a sprite with `left`, `top`, current `sx`/`sy` and bob offsets:

```text
x0 = scale40(1 - left) + bob_x
y0 = 56 + scale40(sy - top - 168) + bob_y
scale40(v) = sign(v) * (abs(v) * 2 / 5)
```

The weapon is clipped to `0 <= x < 128`, `0 <= y < 56`. Destination columns
sample source columns with `scol = ((dx - x0) * 5) / 2`. Source rows are
grouped by destination row; a covered group sets the stencil, and the pixel is
white when at least half of the covered source rows are white. The stencil and
color live in `WMASK`/`WBITS` (`u8[1024]`, stride 16, bit `0x80 >> (x & 7)`).
A body pixel with an outside 4-neighbour becomes white (outline). The blit
iterates only the stencil bounding box. The flash is a solid-white post blit
using the flash sprite's own offsets. Bob is a 10-entry screen-space LUT
(±2 px horizontal, ±1 px vertical), advanced every moving frame.

### Wiring

`player` exposes read-and-clear `take_fire_event()` / `take_move_event()`,
set by `fire()`, `fire_line()` and `move()`. Both entries (manual and
autopilot) call `weapon.tick()` after `player.tick()` and before
`render.frame()`; `render.frame()` calls `weapon.draw()` after world sprites,
gated by `!WALLS_ONLY`. `reset()` runs on spawn, death and level transition.
`probe_weapon` uses the same state machine and rasterizer through a debug
setter compiled only with `--feature probe_weapon`.

## Acceptance

- Five weapons visible; READY, FIRE, flash, bob, LOWER/RAISE work.
- `test_render`, `test_doors`, `test_hud`, `test_reference` stay bit-identical.
- Walkthrough totals and outcome stay identical to the pre-change baseline.
- New `test_weapon_state` and `test_weapon_render` pass.
- Firmware fits 256 KiB, data+bss fits 192 KiB, assets unchanged.
- Fixed-scene guest instructions regress by no more than 10%; weapon workload
  is measured separately.
- README and R-DOOM-1 changelog record the deviation and the numbers.

## Changelog

- 2026-12-10 — created — R-DOOM-3 plan and acceptance criteria.
- 2026-12-10 — implemented — state machine, stencil+outline rasterizer,
  muzzle flash with light 1/2, movement bob and raise/lower. Fixed render
  cameras, the door golden and the 3336-frame walkthrough stay bit-identical.
  A 16-frame stream costs +4.02% guest instructions and +5.36% loads; the
  host benchmark is 0.550 ms/frame. Firmware is 81,284 B, data+bss 35,628 B,
  combined image 698,158 B; assets are unchanged at 436,014 B. New
  `test_weapon_state.sh` and `test_weapon_render.sh` pass.
