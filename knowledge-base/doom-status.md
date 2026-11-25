# Doom port status

Date: 2026-11-25
Branch: `feature/doom-port`; no push.

## Verified

- M0 compiler probe: structs, nested arrays, static aggregate init, `@addr_of`, `@read_volatile_u32`, QEMU loader.
- M1 asset converter: 436,014 B / 443,386 B budget; 65 textures, 34 flats, 483 sprites, two maps; posts, masks, sector fields, blockmap; 16/16 unit tests; independent M1 review PASS.
- M2 runtime: asset container, map view, fixed point, QEMU/host frame equality; independent M2 review PASS.
- M3 renderer: BSP walls, flats, sky, sprites with per-pixel z-buffer; near-clip fixed with `ratio16`/`interp16`; four-camera wall oracle diff 0/0/29/0 bits (E1M2 spawn 0.354%, within 1%); independent M3 re-review PASS.
- M4: movement, collision, doors, QEMU tape tests. `wall_between` overflow fixed by converting 16.16 deltas to map units before the cross products; `test_m4.sh` now passes movement/combat/door, `test_keys.sh` passes red key + red door.
- M6 not verified: radius-1 route is invalid; radius-16 route/test still fails.
- M5 partial: keys/red door, chainsaw, barrels, armor absorption, monster LOS/hitscan nearest; many specials/HUD/step/lift gaps remain; M5 review is FAIL but the M4 combat probe is green after the LOS fix.
- M7: host render 1.061 ms/frame; flash image 60,752 B; assets 436,014 B; data+bss 29,836 B.
- Flash layer builds; hardware timing/display not verified.

## Open blockers

1. M5 acceptance not met: line/sector specials 9/36/46/48/62/88/103; floor height/step limit; full HUD; `doom_flash` E1M1→E1M2 transition. `test_m4`/`test_keys` now pass.
2. M6 acceptance not met: no collision-valid start-to-exit run at radius 16.
3. No board verification; display/keypad/timing remain QEMU-only assumptions.

## Tests

`examples/doom/tests/`: `test_wad.py`, `test_build.py`, `test_probe.sh`, `test_assets_qemu.sh`, `test_runtime.sh`, `test_render.sh`, `test_reference.sh`, `test_determinism.sh`, `test_m4.sh` (currently red), `test_walk.sh` (radius-1 era, must be rewritten), `test_size.sh`, `test_perf.sh`.
