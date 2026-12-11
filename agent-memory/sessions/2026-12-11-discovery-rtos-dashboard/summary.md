# Progress

Spec: R-RTOS-LIVE-1. Completed the F407 SRAM viewer workload, managed VS Code profile and three dashboard panels. The real DAP launch verified the ELF and stopped in rtos_entry with Idle, Sampler and Worker. With the CPU running, 159 chart intervals and 2701 trace events in the last 30 seconds showed 13.71–63.71% non-idle time and 30 assignments/s. JSONL replay matched the live model. All 19 extension tests passed. The installed 0.1.11 VSIX rendered the recording at 480 and 980 px in Chromium. The SDK1 debug build also passed.

BIN, ELF, recording and screenshot are under examples/luch-rtos/build/f4discovery/viewer/. Reset returns to the installed Flash program.

The final dashboard also has one independent percent chart per task below the comparison chart. Chromium smoke tests at 480 and 980 px verified each curve, its numeric reading and task filtering against the Discovery recording. Repacked and installed the updated VSIX.

0.1.12 fixes scroll reset on live refresh. With eight simulated tasks (including Idle), Chrome verified all eleven panels, their live readouts, native thumb drags down/up and wheel scrolling during 90 ms updates at 480 × 350 and 980 × 350. Both returned to the top from the last task. All 19 extension tests passed. Installed the updated VSIX.

The F407 viewer firmware now runs eight real tasks. Hardware capture discovery-eight.jsonl covers 30.903 target seconds, 2077 switches across all IDs, 76 successful SignalRx semaphore wakes and 60 TimeoutProbe semaphore timeouts. Debugger commands on fresh launches triggered task 8 UsageFault and forced HardFault at PC 0x20000788 (UDF); both captured a valid frame and marked RTDV fault. The B1 gestures were not exercised manually. Ran normal workload again and verified eleven panels through installed 0.1.12 playback. New screenshot dashboard-eight.png is alongside the ELF and BIN.

Delivery completed: `a47d9d1` added live firmware/telemetry, `737bb47` added the debugger dashboard, and `18ac5bb` recorded architecture and hardware checks. Pushed `luch-rtos` and updated PR #24; remote HEAD matches `18ac5bba726f6d0e3d974c022246fa9bee8d4b34`.

Final verification: 19/19 extension tests passed; adapter `mvn test` succeeded; Discovery viewer and SDK1 selftest-debug SRAM images built; WSL Ubuntu-22.04 QEMU kernel/FIFO/IPC scripts passed. `debug.log` remains untracked and excluded. The user subsequently requested session memory to be committed and pushed. PR review status remains CHANGES_REQUESTED; no new review was requested.
