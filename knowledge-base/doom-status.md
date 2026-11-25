# Doom port status

Date: 2026-11-25
Branch: `feature/doom-port`.

## Verified

- M0 compiler probe: structs, nested arrays, static aggregate init, `@addr_of`, `@read_volatile_u32`, QEMU loader.
- M1 asset converter: 436,014 B / 443,386 B budget; 65 textures, 34 flats, 483 sprites, two maps; posts, masks, sector fields, blockmap; 16/16 unit tests; independent M1 review PASS.
- M2 runtime: asset container, map view, fixed point, QEMU/host frame equality; independent M2 review PASS.
- M3 renderer: BSP walls, flats, sky, sprites with per-pixel z-buffer; near-clip fixed with `ratio16`/`interp16`; four-camera wall oracle diff 0/0/29/0 bits (E1M2 spawn 0.354%, within 1%); independent M3 re-review PASS. Default 1-bit style is H: 5-level flat tones, contrast 20/16, distance-banded wall shading and a darker back side; legacy style remains behind style bit 16.
- M4: movement, collision, doors, QEMU tape tests. `wall_between` overflow fixed by converting 16.16 deltas to map units before the cross products; `test_m4.sh` now passes movement/combat/door, `test_keys.sh` passes red key + red door.
- M6 verified: stateful radius-16 route for E1M1/E1M2 (202/437 waypoints), doors/lifts/key/exit actions; QEMU `test_walk` and `test_walkthrough` pass 2 levels in 3788 ticks, end `(-308,2338)`.
- M5 partial: keys/red door, chainsaw, barrels, armor absorption, monster LOS/hitscan nearest; health/ammo HUD is now 5×7, but armor/messages and several specials/step/lift gaps remain; M5 review is FAIL but the M4 combat probe is green after the LOS fix.
- M7: host render 0.360 ms/frame; flash image 62,800 B; assets 436,014 B; data+bss 30,928 B.
- Current layout: one `src/main.luch`; `entry_qemu`/`entry_flash` and
  `platform_qemu`/`platform_flash` selected by `--profile`; probes live in
  `src/probes/` and are selected by `--feature probe --feature probe_<name>`.
  `examples/doom/src` — единое дерево модулей; пробники выбираются
  feature-флагами.
- Flash layer builds; hardware timing/display not verified.

## Open blockers

1. M5 acceptance not met: line/sector specials 9/36/46/48/62/88/103; floor height/step limit; full HUD; flash-entry E1M1→E1M2 transition. `test_m4`/`test_keys` now pass.
2. No board verification; display/keypad/timing remain QEMU-only assumptions.

## Tests

`examples/doom/tests/`: `test_wad.py`, `test_build.py`,
`test_probe.sh`, `test_assets_qemu.sh`, `test_runtime.sh`, `test_render.sh`,
`test_reference.sh`, `test_determinism.sh`, `test_m4.sh`, `test_keys.sh`,
`test_map.sh`, `test_size.sh`, `test_perf.sh`, `test_video.sh`,
`test_walk.sh` и `test_walkthrough.sh` — зелёные; walkthrough проходит оба
уровня на радиусе 16. Игровые
сборки идут из `src/main.luch` с `--profile qemu|flash`; пробники — с
`--profile qemu --feature probe --feature probe_<name>`. `test_m4.sh`,
`test_keys.sh`, `test_map.sh`, `test_render.sh` и `test_determinism.sh`
используют feature-выбор: `--feature probe --feature probe_<name>`.

Раскладка и команды: [examples/doom/README.md](../examples/doom/README.md).
