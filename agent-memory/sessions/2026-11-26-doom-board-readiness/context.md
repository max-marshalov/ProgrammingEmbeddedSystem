# Session context

- Session: `2026-11-26-doom-board-readiness`
- Date: 2026-11-26
- Branch: `feature/doom-port`
- Current head before final remediation report commit: `e0e548cd72a82daa4a4ed9ae12d66b1c6d1870c0`

## Task

User first requested a repository-grounded list of work to prepare the Doom
port for SDK 1.1M board testing while no board was available. Then requested a
T-13 revalidation plan and, finally, execution of every achievable no-board
item with atomic commits and a final report.

## Constraints discovered

- `docs/` is human-authored and read-only; `docs/vendor/SDK_cLAB` is a GPL
  submodule and must not be edited.
- Generated indexes under `agent-memory/`, `specs/`, `compiler/` are local and
  not committed.
- cLab is not a substitute: F407, RAM-only 76 KiB, no flash; Doom assets alone
  are 436 KiB.
- T-13 "one flash operation per cold boot" is an empirical SDK 1.1M rule, but
  the user raised a defective-board hypothesis. Keep the conservative rule
  until the three-trial A/B protocol is run.
- No board/cLab command may be reported as executed. No hardware claim follows
  from host tests.
- Doom currently ticks once per rendered frame. Fixed 35 Hz is deferred until
  first board measurement per `tasks/T-20261126-doom-fixed-timestep.md`.
- Commit only authored changes with eval `commit`; Conventional Commits.

## Relevant paths

- Plan: `research/doom-board-preparation.md`
- Execution report: `research/doom-board-preparation-execution.md`
- Board contract: `specs/2026-11-25-doom-port.md`
- Flash sources: `examples/doom/src/platform_flash.luch`,
  `examples/doom/src/entry_flash.luch`, `examples/doom/src/autopilot.luch`
- Packager/capture: `examples/doom/tools/build_flash_image.py`,
  `examples/doom/tools/board_capture.py`
- Tests: `examples/doom/tests/test_flash_build.sh`,
  `examples/doom/tests/test_flash_image.py`,
  `examples/doom/tests/test_board_capture.py`
- Runbook/baseline: `examples/doom/BOARD_RUN.md`,
  `research/doom-board-baseline.md`
- Recovery: `experiments/sdk11m-probe/MANUAL_RUN.md`,
  `experiments/sdk11m-probe/src/i2c1.c`,
  `experiments/sdk11m-probe/src/pca9538.c`
- Status: `knowledge-base/doom-status.md`
