# Findings: Luch RTOS selftest and Viewer architecture

- **2026-12-10** ([src](../../examples/luch-rtos/selftest.luch)): Confirmed from source: SDK1 selftest creates Idle plus seven tasks (IDs 1-8); console.c is a native C dispatcher/test harness linked with Luch-generated LLVM objects, while scheduler and IPC remain Luch.
- **2026-12-10** ([src](../../compiler/tools/luch_rtos_gdb.py)): Confirmed from source: --selftest-debug enables rtos_viewer and DWARF; kernel hooks maintain the LUCH_RTOS mirror, and the VS Code panel requests tasks/resources through the bundled GDB Python helper only at a verified halt.
