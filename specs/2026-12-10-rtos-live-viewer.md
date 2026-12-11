# R-RTOS-LIVE-1 · SDK1 live telemetry

Implement the supplied RTOS Live Viewer v1 on the single-core SDK1 SRAM selftest. The reference for the task table is [mcu-debug/rtos-views](https://github.com/mcu-debug/rtos-views). Rows show application task names and preserve numeric identity. Ordinary HALT inspection remains available for earlier firmware.

The debug image publishes the RTDV descriptor, lifecycle, snapshots and overwrite ring in the supplied little-endian wire format. The port owns switch commit and a debug-frozen timer. The kernel reports actual wait and priority transitions. The host checks ELF identity, guards, boot epochs and sequence numbers before presenting data. A bounded event history and JSONL recording support timeline inspection and offline replay.

## Alternatives considered

The existing HALT mirror suffices for stopped inspection but lacks live guards. Polling scheduler fields cannot recover switches. Streaming over UART would take over the selftest console. Use the existing managed OpenOCD instance and its loopback Tcl service for read-only telemetry.

## Verification

Check ABI sizes and field offsets at build time, exercise wrap, contention, loss and replay with synthetic inputs, and check running SDK1 snapshots alongside source debugging. Record hardware observations separately from synthetic checks.

## Changelog

- 2026-12-11 — fill all eight F407 task slots, demonstrate semaphore wakeup and timeout, and trigger UsageFault or escalated HardFault from the fault-control task on demand.

- 2026-12-11 — updated with Discovery SRAM workload and target-time dashboard acceptance.
- 2026-12-11 — added individual task charts alongside the shared comparison, with the same filter, timeline and percent scale.
- 2026-12-11 — preserve dashboard scrolling during telemetry refresh. Test a short viewport with all eight tasks, dragging the scrollbar in both directions while samples arrive.

- 2026-12-10 — created for the named task table, live RTDV transport, timeline and recording.

## STM32F4 Discovery dashboard

Build a separate F407 SRAM debug image with idle, periodic work and an automatic high/low load cycle. Use the existing kernel hooks and RTDV v1 counters. The SDK1 UART lab requires operator input, and the Discovery LED/button demo spends most of its time asleep. Generating samples on the host would bypass the board. A dedicated workload lets a hardware test observe both load phases without input.

Plot 30 seconds of target capture time in live and JSONL replay. Show non-idle context time (100% minus the flagged Idle share), per-task shares and context assignments per second. Unknown counters produce gaps. Reset/build changes discard prior history. Bound sample count independently of event history. Time spent in handlers is charged to the interrupted context.

Verify the image fits SRAM, check the RTDV metadata against the ELF, exercise both workload phases through ST-Link, and test counter deltas, gaps and reset in the host model. Check the rendered dashboard with captured samples.

Render a separate 0–100% chart for every matching task, labeled by name and numeric ID. Its curve uses the same measured share, target time axis and color as its line in the comparison chart. The global panels remain visible when the task filter is applied.

The F407 viewer workload starts Idle plus seven application tasks. Verify repeated switches into every context, successful signal waits, timed-out waits and both load phases. A ninth creation must fail. B1 held then released selects a terminal fault (at least one second for UsageFault, at least three for HardFault). A debugger request provides the same two choices. Normal boot requires no interaction. Verify the exception class, cause, task ID, saved PC and RTDV fault lifecycle on separate runs. Reload SRAM after a fault.
