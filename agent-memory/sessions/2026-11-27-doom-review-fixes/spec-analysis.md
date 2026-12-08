# Specification analysis

- R-DOOM-1 requires exact 128×64 1-bit output, live sector state and reproducible
  QEMU checks; this remediation must not alter accepted rendering behavior.
- Profiler counts remain relative guest work, not F427 cycles or board FPS.
- New regression gates must assert observable frames, stream limits, diagnostics
  and report schema rather than implementation details.
- Resource acceptance remains firmware ≤ `0x40000`, data+bss < 192 KiB and a
  verified 256-KiB-padded combined image.
- Board acceptance remains deferred until SDK-1.1M is available.
