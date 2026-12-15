# Discovery RTOS dashboard

Spec: R-RTOS-LIVE-1. Build a repeatable STM32F407 SRAM workload, plot measured task and system metrics in RTOS Viewer, and verify through ST-Link.

[Hardware and UI verification record](../agent-memory/sessions/2026-12-11-discovery-rtos-dashboard/summary.md). [Capture counts and SHA-256](../research/evidence/2026-12-11-discovery-eight-summary.json) were extracted from the archived JSONL on 2026-12-15. The capture and screenshot names below refer to local artifacts.

Done 2026-12-11. The managed DAP profile loaded the image, verified its sections and reached rtos_entry. The Discovery hardware test observed both load phases and replayed the recording. All 19 extension tests passed; the installed dashboard rendered at two panel widths.

Each task now also has its own labeled chart. Checked all three against the replayed values and filtered to Worker alone at 480 and 980 px.

Fixed scroll position during telemetry updates in 0.1.12. Native scrollbar drag and wheel passed at two viewport widths with eight simulated tasks. Firmware was unchanged for this UI fix.

Follow-up firmware completed on physical F407. The viewer now fills eight slots. A 30.903 s capture verified repeated switches into every context, successful semaphore waits and timeouts. Both operator-selectable fault paths passed via the GDB command input on fresh boots. The final normal run produced discovery-eight.jsonl and dashboard-eight.png.
