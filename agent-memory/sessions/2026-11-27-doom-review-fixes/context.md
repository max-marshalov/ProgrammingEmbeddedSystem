# Review remediation session

- Objective: fix all findings from the `feature/doom-port...perf/doom-qemu-perf`
  review requested in m01170; make atomic commits.
- Spec: R-DOOM-1 — `specs/2026-11-25-doom-port.md`.
- Task: `tasks/T-20261127-doom-review-fixes.md`.
- Related: [[2026-11-27-doom-qemu-perf-plan]], [[2026-11-27-doom-flat-span]].

## Repository facts

- Branch `perf/doom-qemu-perf`, starting HEAD `f707b64`.
- Task-capture commit: `f5d554b44e863e43eb42fdbcb3e668018f820b5d`.
- Renderer output and full 3336-frame route are accepted and must remain exact.
- Current render frame hashes: `a96a023a…`, `3fc5e3a5…`, `73505a80…`, `634d341c…`.
- Current firmware 74,976 B; combined 698,158 B; combined SHA-256
  `338e85e21a27a121184f6fc0ca9ad1fbef4e17eef6fe453803fabc6add38bd44`.
- Profiler/test implementation commit: `9a1108166689fc244c133d3f9e14607ecdf32c76`.

## Constraints

- Preserve frames, diagnostics, live sector state and QEMU relative metrics.
- Do not edit `docs/`; do not commit generated indexes or build artifacts.
- Atomic Conventional Commits; no push unless requested.
- Use local task workflow; no GitHub issue is involved.
