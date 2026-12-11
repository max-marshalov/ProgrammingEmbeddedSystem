# Design decision

Use the second, read-only OpenOCD channel and a separately versioned telemetry descriptor. HALT-only polling misses transitions and UART is already used by the acceptance console.
