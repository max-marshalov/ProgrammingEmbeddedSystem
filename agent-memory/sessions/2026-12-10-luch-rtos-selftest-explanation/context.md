# Luch RTOS selftest explanation

- Objective: explain the SDK1 selftest tasks, Luch/C interop, and RTOS Viewer from repository sources.
- Primary sources: `examples/luch-rtos/selftest.luch`, `selftest/console.c`, `selftest/registers.S`, `build.sh`, `kernel.luch`, `port/context.S`.
- Viewer sources: `compiler/runtime/rtos_debug.luch`, `compiler/tools/luch_rtos_gdb.py`, `vscode-luch-debug/client/diagnostics.js`, adapter `Diagnostics.kt`.
- Confirmed: eight RTOS tasks including Idle; fixed C dispatcher; Luch functions use the `luch_` ABI prefix; normal and debug images differ by the optional recorder.
- No code or behavior changes requested. Related skill: [[deep-research]].
