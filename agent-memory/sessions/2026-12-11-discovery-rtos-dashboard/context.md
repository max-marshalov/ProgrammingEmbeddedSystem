# Discovery RTOS dashboard

Spec: R-RTOS-LIVE-1. Task: tasks/T-20261211-discovery-rtos-dashboard.md. Extend the existing working-tree RTDV implementation in [[2026-12-10-rtos-live-viewer]]. Use the external ST-Link and the F407 SRAM linker layout.

Follow-up: an eight-task browser fixture at 980 × 350 reproduced a vertical scroll reset from 1044 px to 0 on the next display frame.

Firmware follow-up: exercise eight contexts on Discovery, include semaphore wakeups and timeouts, keep terminal fault injection operator-controlled and verify fault records before restoring the normal running workload.

Delivery: split the reviewed working tree into atomic commits, push `luch-rtos`, and update PR #24 with the dashboard and verification evidence. Exclude `debug.log`; include session memory by subsequent user request.
