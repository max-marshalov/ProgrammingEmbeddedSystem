# Spec analysis

- R-DOOM-1 requires exact 128×64 1-bit output, live sector state and reproducible QEMU checks.
- Task acceptance: lower guest instructions on four cameras and 16/256 frames; loads/stores must not grow.
- Exact-output gates: render/reference/runtime/determinism/doors/HUD.
- Resource gates: firmware ≤ 0x40000, data+bss < 192 KiB, combined image/sidecar valid.
- Full rendered route must match the baseline byte-for-byte.
- Non-goals: wall/sprite/HUD batching, ZBUF layout changes, board pipeline/timing.
