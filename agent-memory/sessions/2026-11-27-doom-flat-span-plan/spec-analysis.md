# Specification analysis

## R-DOOM-1 contract

- The renderer produces a full 128×64, 1-bit framebuffer with live sector state.
- Existing fixed-point, dithering and wall/sprite/HUD output are regression
  contracts, not implementation details.
- QEMU is used for reproducible functional and relative dynamic-work checks.
  It does not model F427 cache/ART, flash wait states, I2C or SSD1306.
- Resource acceptance remains firmware ≤ `0x40000` and total RAM budget under
  192 KiB SRAM plus 64 KiB CCM.
- Board acceptance requires 15–24 fps at 400 kHz, minimum 10 fps, and remains
  deferred.

## Planned behavior-neutral change

`fill_column` currently calls `platform.plot` per pixel. The plan adds a masked
page-byte write and groups vertical flat/sky spans into at most eight bits.
`plot_page` preserves `(old & ~clear) | set`, including the historical behavior
where false pixels clear previously drawn bits. ZBUF is updated for the same
flat pixels and in the same order; its row-major layout is unchanged.

## Acceptance evidence

- Four fixed render cameras and 16/256-frame `probe_stream` workloads.
- Exact reference frames, door golden, sprite pixels and diagnostics.
- Full 3336-frame raw route compared byte-for-byte against baseline.
- Firmware, RAM, flash image and sidecar checks.
- Any accepted implementation commit includes the R-DOOM-1 changelog entry.

## Open hardware dependency

Only target-board DWT/fps measurements can establish whether the reduced QEMU
instruction count improves real frame time. This plan makes no such claim.
