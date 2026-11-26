# Session summary

## Goal

Plan a reproducible TCG-profiling and renderer-optimization workflow for Doom
without board access. User request: m00155.

## Completed

- Reviewed project workflow, R-DOOM-1, Doom probes/tests and existing board task.
- Confirmed the performance-coverage gap: `probe_walk`/`test_walkthrough.sh`
  does not render each frame; `probe_stream` does.
- Created `tasks/T-20261127-doom-qemu-perf.md` with status `backlog`.
- Added the task to the `TASKS.md` changelog.

## Plan contents

- Freeze image/tool hashes and existing regression baseline.
- Add a minimal QEMU TCG plugin plus a runner that reuses `qemu_probe.py`.
- Self-test exact dynamic instruction counts and repeatability.
- Profile fixed camera workloads and short/full `probe_stream` routes.
- Optimize only measured hot paths; preserve exact frames and game state.
- Run focused regression, full rendered route, size and flash gates.
- Report QEMU counters as relative metrics, never target FPS/cycles.

## Current state

Planning complete. Status remains `backlog`; implementation not started.
Next action requires an explicit instruction to execute the task.
