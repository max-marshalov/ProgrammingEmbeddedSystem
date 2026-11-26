# Context

## Goal

Original request (m00679): plan byte-span rendering for `fill_column`; that
planning request did not authorize implementation. The later implementation is
accepted and this planning session has no open objective.

## Repository state

- Branch `perf/doom-qemu-perf`, clean planning HEAD `5d96f6e`.
- Parent task: `tasks/T-20261127-doom-qemu-perf.md` (done).
- Task `tasks/T-20261127-doom-flat-span.md`: backlog at planning, now done.
- Specification: `specs/2026-11-25-doom-port.md`, R-DOOM-1.

## Constraints

- Preserve exact 128×64 1-bit frames, HUD, sprite pixels, diagnostics and game
  state.
- Preserve live sector ceiling/floor/light behavior and existing fixed-point
  rounding.
- Do not change ZBUF layout in this task; vertical writes are strided.
- QEMU counters are relative dynamic-work evidence, not F427 cycles or FPS.
- Firmware ≤ `0x40000`; data+bss < 192 KiB.
- Never write `docs/`; generated indexes are rebuilt, never hand-edited.

## Baseline anchors

- `research/doom-qemu-perf-2026-11-27.md`: 58,394,390 guest instructions
  for 16 frames; top-32 `fill_column` blocks sum to 28,778,991.
- Full raw route SHA-256:
  `ce3321c80860c4a5c3c2719e024512779f917a5f2027338965aa481509caae98`.
- Baseline firmware 74,784 B; assets 436,014 B; data+bss 33,508 B.
- Board acceptance remains open; no target board is available.
