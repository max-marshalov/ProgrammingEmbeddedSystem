# Doom: QEMU TCG performance run — 2026-11-27

## Scope

- Branch: `perf/doom-qemu-perf`.
- Baseline source: `e3b7c43` (`feature/doom-port`).
- Target image without board access: `netduinoplus2`, STM32F405, QEMU 11.1.3.
- Compiler SHA-256: `59988a480b8e2ec0b6d1cc5db123a316c9839dfa146aacc4c432da4133c97de4`.
- Asset pack SHA-256: `08841ea05c8ca9269bf3d9b7143b19c522ac81b586ad070a5e6198c13022ba46`.
- Baseline `probe_render` BIN SHA-256: `5ef023b6530a1fcb5ef124bb7d551c4eb843c7233d2da81d6a49b1a801e92d65`.
- Baseline `probe_render` ELF SHA-256: `de13ffa5c06233cec99c7d61587f1be57a965d2bb2ea23ba5a0ce71296146892`.

The counters are executed guest instructions, executed translation blocks, loads
and stores. They are deterministic for the same binary, tape and QEMU version.
They are not STM32F427 cycles, milliseconds or FPS. QEMU wall time, `-icount`
and the x86 host benchmark are not used as target timing evidence.

Commands:

```sh
cd examples/doom
python3 tests/test_qemu_perf.py
python3 tools/qemu_perf.py --workload render --repeat 4
python3 tools/qemu_perf.py --workload stream --frames 16
python3 tools/qemu_perf.py --workload stream --frames 256
python3 tools/capture_stream.py --frames 3336 --keep-raw --format mp4
```

Machine-readable reports are local under `examples/doom/build/qemu-perf/`;
that directory is gitignored and is reproduced by the commands above, not a
tracked source. The plugin self-test compares two identical runs exactly and
verifies render/stream repeatability and counter growth.

## Measured hotspot

For four renders per camera, the top-32 `fill_column` translation blocks account
for the following executed instruction counts:

| Workload | `fill_column` in top 32 | `draw_band` in top 32 |
|---|---:|---:|
| E1M1 spawn | 11,820,352 | 2,006,884 |
| E1M1 room | 7,884,972 | 3,207,536 |
| E1M2 spawn | 24,959,720 | 2,596,512 |
| E1M2 room | 23,222,612 | 5,793,840 |

On the first 16 gameplay frames, the top-32 `fill_column` blocks total
28,778,991 of 58,394,390 guest instructions before flat-span batching.

`render_things` did not enter the top 32. Disassembly showed that `fill_column`
inlined light adjustment and flat tone calculation and recomputed them for each
ceiling/floor pixel. It also loaded the complete raw sector record only to read
the static ceiling picture, while ceiling/floor/light values must remain live.

## Accepted optimization

`fill_column` now:

- reads only the static `sector_ceiling_pic` through a narrow accessor;
- keeps live `ceiling_height`, `floor_height` and `sector_light` reads;
- computes adjusted light, flat tone and legacy threshold once per column;
- computes the Z-buffer depth once per column;
- preserves pixel order, DITHER2/legacy thresholds, sky handling and Z-buffer updates.

### Render workload, four frames per camera

| Workload | Instructions before | Instructions after | Change | Loads before | Loads after | Change |
|---|---:|---:|---:|---:|---:|---:|
| E1M1 spawn | 17,575,292 | 14,271,988 | −18.80% | 3,431,820 | 2,961,620 | −13.70% |
| E1M1 room | 14,652,787 | 12,435,255 | −15.13% | 2,962,414 | 2,626,334 | −11.34% |
| E1M2 spawn | 34,793,416 | 27,926,512 | −19.74% | 6,540,948 | 5,556,040 | −15.06% |
| E1M2 room | 36,274,082 | 29,772,054 | −17.92% | 6,879,440 | 5,957,224 | −13.41% |

Executed blocks fell by 2.46–4.79%. Stores fell by only 0.37–0.92%, as expected:
the volatile framebuffer and Z-buffer traffic remains.

### Rendered gameplay

For the first 16 frames of `probe_stream`:

| Counter | Before | After | Change |
|---|---:|---:|---:|
| Instructions | 69,557,336 | 58,394,390 | −16.05% |
| Executed blocks | 8,171,630 | 7,593,561 | −7.07% |
| Loads | 13,959,698 | 12,349,677 | −11.53% |
| Stores | 5,479,330 | 5,440,402 | −0.71% |

Final frame SHA-256, map, route index, player position and diagnostics are
identical.

For the planned 256-frame gameplay workload:

| Counter | Before | After | Change |
|---|---:|---:|---:|
| Instructions | 1,014,385,594 | 856,305,115 | −15.58% |
| Executed blocks | 115,130,229 | 106,888,361 | −7.16% |
| Loads | 203,931,319 | 181,290,112 | −11.10% |
| Stores | 80,425,102 | 79,904,953 | −0.65% |

The 256-frame final image, map, route index, player position and diagnostics are
also identical. The 16- and 256-frame reports use the same fixed workload
definition; the full 3336-frame route is checked separately without plugin
overhead.

## Accepted flat-span batching

The follow-up optimization replaces per-pixel `platform.plot` calls in flat/sky
column spans with one page RMW for up to eight vertical pixels:

- both platforms expose `plot_page(x, page, set_bits, clear_bits)`;
- masks cover only valid page rows; false pixels remain in `clear_bits`;
- ZBUF updates stay in the same per-row loop and only for flat pixels;
- ceiling, floor and light reads remain live;
- wall, sprite and HUD paths still use the existing `plot`.

The span loops are intentionally inline. Luch did not inline the first helper
prototypes at `-Os`; their call/spill overhead erased the store reduction.
Inlining without merging ZBUF updates also lost the win. Moving ZBUF updates
into the mask-building row loops shortened live ranges enough to reduce both
loads and stores.

### Render workload, four frames per camera

| Workload | Instructions before | Instructions after | Change |
|---|---:|---:|---:|
| E1M1 spawn | 14,271,988 | 13,278,152 | −6.96% |
| E1M1 room | 12,435,255 | 11,635,887 | −6.43% |
| E1M2 spawn | 27,926,512 | 25,730,204 | −7.86% |
| E1M2 room | 29,772,054 | 27,807,222 | −6.60% |

| Workload | Loads before | Loads after | Change | Stores before | Stores after | Change |
|---|---:|---:|---:|---:|---:|---:|
| E1M1 spawn | 2,961,620 | 2,649,816 | −10.53% | 1,273,334 | 1,214,382 | −4.63% |
| E1M1 room | 2,626,334 | 2,410,546 | −8.22% | 1,149,345 | 1,103,797 | −3.96% |
| E1M2 spawn | 5,556,040 | 4,878,572 | −12.19% | 2,329,792 | 2,202,468 | −5.47% |
| E1M2 room | 5,957,224 | 5,339,620 | −10.37% | 2,533,970 | 2,413,154 | −4.77% |

Top-32 `fill_column` contribution fell from 8.59M/5.59M/18.12M/16.63M to
7.17M/4.61M/15.09M/14.08M instructions across E1M1 spawn/room and E1M2
spawn/room. `render_things` still did not enter the top 32.

### Rendered gameplay

| Workload | Instructions before | Instructions after | Change | Loads before | Loads after | Stores before | Stores after |
|---|---:|---:|---:|---:|---:|---:|---:|
| 16 frames | 58,394,390 | 54,736,182 | −6.26% | 12,349,677 | 11,238,153 | 5,440,402 | 5,234,759 |
| 256 frames | 856,305,115 | 806,553,946 | −5.81% | 181,290,112 | 165,879,930 | 79,904,953 | 77,059,804 |

Loads fell 9.00%/8.50% and stores fell 3.78%/3.56% for 16/256 frames.
All final frame hashes and game state fields remain identical. Reports are
`examples/doom/build/qemu-perf/flat-span-after-render.json`,
`flat-span-after-stream16.json` and `flat-span-after-stream256.json`; matching
`flat-span-before-*` files are the immediate baseline.
Review-fixes reruns under `review-fixes-{render,stream16,stream256}.json` match
all instruction/block/load/store counters, frame hashes and stream diagnostics.

Image-size sequence: the hoisting result was 74,784 B, the accepted board `-Os`
image was 74,912 B, and flat-span batching is 74,976 B. The packer pads firmware
to 262,144 B before appending 436,014 B of assets, so every combined image is
698,158 B. Current firmware SHA-256:
`b578a07a694b813be50fe85bb4b5494993b11d2908644b16235998fb2d461678`; ELF
SHA-256 `aace5d5ad3cfcc984dee52b29a53f18be15b8416f368156e30c0987e6c2a6081`;
combined SHA-256
`338e85e21a27a121184f6fc0ca9ad1fbef4e17eef6fe453803fabc6add38bd44`.

## Exact-output gates

- `test_render.sh`: exact SHA-256 for E1M1 spawn/room and E1M2 spawn/room:
  `a96a023ae4ab33ef5829e4e74fa4ea83e23aaa1e7750ac3f2796e37f991efab4`,
  `3fc5e3a5078b8d29a1312e66f78755d36c09fe9ba863879d8beed6357f715c3a`,
  `73505a80978e28a5138e957ae360f5b62adbe79e13b4d203394c314cc6495263`,
  `634d341c02877fa530ba6d92ac6adcfa4158108ea9dedba7e726893f3ba2e88b`.
- `test_reference.sh`: all four wall oracles differ by 0 bits.
- `test_doors.sh`: pinned frame SHA-256 matches.
- `test_hud.sh`: labels, opened door and gaps pass.
- `test_determinism.sh`: identical non-blank 1024-byte frames.
- Full rendered route: 3336 frames, raw stream SHA-256 before and after
  `ce3321c80860c4a5c3c2719e024512779f917a5f2027338965aa481509caae98`;
  `cmp` reports no difference.
- `test_runtime.sh`: QEMU and host frames identical, 1188 set pixels.
- `test_walkthrough.sh`: 2 levels, 3336 ticks.
- `test_size.sh`: firmware 74,976 B, assets 436,014 B, data+bss 33,508 B.
- `test_flash_build.sh`, `test_flash_image.py` (16 tests) and
  `test_qemu_perf.py` (6 tests: render/stream, schema/symbols, stale report,
  malformed schema/counters, truncated dump and timeout error) pass.
- Current combined image: 698,158 B, SHA-256
  `338e85e21a27a121184f6fc0ca9ad1fbef4e17eef6fe453803fabc6add38bd44`;
  generated sidecar verifies.

The unchanged 3336-frame raw hash covers flats, sky, walls, HUD, sprites, doors,
specials and the E1M1→E1M2 transition along the deterministic route.

## Candidates not accepted in this run

- Sprite division removal: source inspection identifies remaining divisions,
  but `render_things` did not enter the measured top 32. No change was made
  without a measured gameplay hotspot.
- Wall-band rewrites: previous work already removed per-pixel division and
  caches metadata. The current profile does not justify another rewrite.
- Removing false `platform.plot` writes without preserving their clear semantics
  remains rejected: those writes clear stale framebuffer bits.
- Unmasked coalescing through the existing per-pixel `plot` contract remains
  outside this run. The accepted `plot_page` API is the explicit, bounded
  page-RMW exception documented above.

## Board continuation

This run does not close R-DOOM-1 board acceptance. It does not measure I2C,
SSD1306, flash wait states, ART/cache or DWT, and it cannot predict F427 FPS.
When SDK-1.1M is available, repeat the manual/autopilot/warm-reset capture from
`T-20261126-doom-board-perf` and require 400 kHz with zero I2C errors.

Earlier implementation commits: `3a84878d025d0bf18a49dcc3b28c39e82d079f2e`
(profiler) and `d126754163915635c898d7bd720f1fa31013cdc9` (flat-column
hoisting). Flat-span evidence is recorded in
`tasks/T-20261127-doom-flat-span.md`.

- Profiler/regression hardening: `9a1108166689fc244c133d3f9e14607ecdf32c76`.
- Follow-up review hardening normalizes `TimeoutExpired` and skips the profiler
  self-test when the GLib development package is unavailable.
