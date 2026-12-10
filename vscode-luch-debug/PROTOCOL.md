# Luch Debug Adapter Protocol v1

The extension host launches `java -jar adapter/target/luch-debug-adapter.jar` and exchanges DAP messages framed by UTF-8 byte length over stdio. GDB/MI2 owns execution, breakpoints, frames and halted inspection. A managed QEMU session also owns a private QMP socket. Live reads on that socket use bounded SRAM ranges and QEMU's physical memory inspection command.

| Custom request | Arguments and result |
|---|---|
| `luch.fault.snapshot` | Cortex-M4 halt snapshot. Returns named rows with SCB register values, active flags and available exception frame information. |
| `luch.rtos.snapshot` | Reads the stopped Luch RTOS v1 diagnostic descriptor with the bundled GDB helper. Returns tasks and resources. |
| `luch.trace.start`, `luch.trace.stop` | Configure a halted managed F407 OpenOCD session for source `rtt` or `swo`. SWO needs numeric `clockHz` and `baud`. Start returns a loopback TCP port. |
| `luch.getCapabilities` | Returns `protocolVersion`, `runningRead`, `liveReason`, `sfr` and `liveWrite`. |
| `luch.getTargetState` | Returns state, target kind, ownership, generation, stop epoch and live availability. |
| `luch.live.setExpressions` | A strictly newer `revision` replaces the array of expression strings. Returns the active revision. Maximum 128 expressions. |
| `luch.live.subscribe`, `luch.live.unsubscribe` | Register `consumerId` (`view` or `plot`) or remove the returned `subscriptionId`. Both consumers share a sampler. |
| `luch.live.setEnabled`, `luch.live.sampleNow` | Enable or pause the sampling timer, or request a single batch at the current state. |
| `luch.registers.list`, `luch.registers.write` | List named CPU registers at a halt. A write accepts a general-purpose register name r0–r12, a 32-bit hex value, confirmation and the current generation and stop epoch. |
| `luch.sfr.list`, `luch.sfr.describe`, `luch.sfr.read` | Catalog IDs, fields, enumeration labels, addresses and restrictions from the profile SVD. Manual reads accept an allowed ID and return its value. |
| `luch.memory.resolve` | Resolve a static storage path from the session ELF, returning its address and generation. |
| `luch.memory.readRunning` | Read 1–256 SRAM bytes through the active QMP or opt-in OpenOCD Tcl reader, with address and generation. Returns base64 data and the unreadable tail count. |
| `luch.memory.write` | A confirmed halted write accepts `address`, `hex`, `confirmed`, `generation` and `stopEpoch`. Returns the verified byte count. Maximum 256 SRAM bytes. An error can leave a partial write in memory. |
| `luch.target.reset` | An explicit halted OpenOCD launch accepts `after` set to `halt` or `run`. Reload uses a new debug session and VS Code's build task. |

`luch.target.state` carries a target state snapshot. `luch.live.samples` includes the revision, generation, stop epoch, execution state, Unix timestamp in milliseconds, monotonic timestamp, rates and the per-expression rows. Each successful row has a string value and type. Unavailable rows carry a reason. Consumers discard a batch from an obsolete session, revision, generation or stop epoch. A sample never synthesizes a standard DAP stop or continue event.
