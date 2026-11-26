# Flat-span renderer session

- Objective: execute `tasks/T-20261127-doom-flat-span.md` on `perf/doom-qemu-perf`.
- Spec: R-DOOM-1 (`specs/2026-11-25-doom-port.md`).
- Parent: `tasks/T-20261127-doom-qemu-perf.md`.
- Board unavailable; QEMU evidence is relative, not F427 cycles/FPS.
- Files: `examples/doom/src/render.luch`, `platform_qemu.luch`, `platform_flash.luch`.
- Contract: page RMW `(old & ~clear_bits) | set_bits`; disjoint masks; valid rows only.
- Preserve live sector ceiling/floor/light, rounding, false-pixel clearing, row-major ZBUF, wall/sprite/HUD paths.
- Verification: exact gates, four render cameras, 16/256 rendered gameplay, full 3336-frame route, size/flash image.
- Final artifacts and counters: `research/doom-qemu-perf-2026-11-27.md`.
