# Session summary

## Goal

Plan and execute a reproducible TCG-profiling and renderer-optimization workflow
for Doom without board access. User requests: m00155, then m00275.

## Completed

- Reviewed project workflow, R-DOOM-1, Doom probes/tests and existing board task.
- Confirmed the performance-coverage gap: `probe_walk`/`test_walkthrough.sh`
  does not render each frame; `probe_stream` does.
- Created `tasks/T-20261127-doom-qemu-perf.md` with status `backlog`.
- Added the task to the `TASKS.md` changelog.
- Executed the task on `perf/doom-qemu-perf`; task status is `done`.
- Added deterministic QEMU TCG counters, fixed render/gameplay workloads and
  repeatability self-tests.
- Optimized measured `fill_column` flat lighting and Z-depth work.
- Instructions fell 15.13–19.74% on four cameras, 16.05% on 16 gameplay frames
  and 15.58% on 256 gameplay frames.
- Reference frames, door golden and all 3336 rendered route frames are identical.
- Focused tests, full walkthrough, size, flash build/image and profiler checks pass.
- Implementation commits: `3a84878d`, `d1267541`, `e8c1a26` and `9a110816`.

## Plan contents

- Freeze image/tool hashes and existing regression baseline.
- Add a minimal QEMU TCG plugin plus a runner that reuses `qemu_probe.py`.
- Self-test exact dynamic instruction counts and repeatability.
- Profile fixed camera workloads and short/full `probe_stream` routes.
- Optimize only measured hot paths; preserve exact frames and game state.
- Run focused regression, full rendered route, size and flash gates.
- Report QEMU counters as relative metrics, never target FPS/cycles.

## Current state

QEMU execution and documentation are complete. Final report:
`research/doom-qemu-perf-2026-11-27.md`. Board acceptance remains open; the
optimized image has not been flashed and the latest measured board result remains
14.51 FPS.
