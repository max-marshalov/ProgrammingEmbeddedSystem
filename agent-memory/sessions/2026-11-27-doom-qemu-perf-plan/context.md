# Session context

## Objective

User request (m00155): plan the recommended QEMU/TCG performance workflow for
Doom, without starting implementation. Open objectives: deliver the written plan
and record it in the repository (m00155).

## Contract and links

- Spec: R-DOOM-1 — `specs/2026-11-25-doom-port.md`.
- Task: `tasks/T-20261127-doom-qemu-perf.md`.
- Parent: `tasks/T-20261126-doom-board-perf.md`.
- Related: [[2026-11-26-doom-board-readiness]].

## Repository facts

- Branch `perf/doom-qemu-perf`, planning baseline HEAD `e3b7c43`; implementation
  commits `3a84878d` and `d1267541`.
- QEMU 11.1.3 `netduinoplus2` models F405 and has no I2C/GPIO/SSD1306.
- `probe_walk` checks game logic but does not render each frame; `probe_stream`
  is the rendered route workload.
- Existing gates cover exact frames, live door state, determinism, two-level
  walkthrough, flash build and memory budgets.

## Decisions

- Use dynamic guest instruction/memory counters as relative CPU metrics.
- Never equate QEMU wall time or `-icount` with F427 cycles/FPS.
- Keep final board acceptance blocked on SDK-1.1M access.
- Implemented only the measured flat-column optimization; did not rewrite walls
  or sprites because their measured cost did not justify a separate change.
