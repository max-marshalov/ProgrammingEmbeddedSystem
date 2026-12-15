# Luch RTOS selftest explanation

- Read the complete selftest, its C console, register fixture, build/link path, scheduler hooks, GDB helper, and VS Code tree provider.
- Established the task ID/priority map and the purpose of automatic and manual checks.
- Established that RTOS Viewer reads a halted target's `LUCH_RTOS` mirror through GDB/Python, not scheduler internals directly and not while running.
- Final explanation distinguishes the C test harness from the Luch kernel, traces the mixed-language startup, and covers the manual `M H U` priority-inheritance experiment.
- Viewer limitations recorded: halt-only tasks/mutexes, separate from GDB threads, and no published saved task contexts in the current selftest port.
- Outcome: source-backed explanation completed; no production files changed and no tests were needed for this read-only request.
