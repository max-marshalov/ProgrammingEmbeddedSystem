# SDK1 selftest debug profile

- Task: launch the interactive RTOS acceptance firmware from Luch Debug.
- Decisions: target the SDK-1.1M SRAM image from [[2026-12-08-luch-rtos]] and build source-level debug information.
- Outcome: the workspace profile builds the SDK1 selftest, prepares MSP and PRIMASK through managed OpenOCD and uses GDB to load the ELF into SRAM. Verified the Windows build, DWARF, extension preflight and OpenOCD configuration. The installed adapter loaded the ELF into a QEMU GDB target and stopped at selftest.luch:94. Physical JTAG was not exercised.
- Windows F5 follow-up: FT2232 0403:6010 at bus 2-3 was Shared in usbipd, and both MI_00 and MI_01 used FTDIBUS. Documented WinUSB for JTAG interface 0. Driver installation and physical retest pending.
- Subsequent hardware run (FT2232 bus 2-2, UART COM5): added the optional recorder to `--selftest-debug`. The installed Luch Debug adapter returned eight tasks and two mutexes at `luch_rtos_entry`. The board reported 12/12 PASS. After M/H the snapshot showed mutex 1 owned by task 5, priority 5 instead of base 16, and task 4 waiting; after U priority returned to 16 and both owners were zero. Verified that the ordinary optimized selftest links neither the recorder nor its hook.
