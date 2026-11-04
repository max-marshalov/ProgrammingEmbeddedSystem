# Reasoning

- A C prototype is enough to validate `PRIMASK` nesting, exit paths,
  interrupt latency, SysTick loss, UART overrun and fault escalation.
- The probes deliberately avoid calling `printf` or the OLED from an
  ISR; ISRs record only DWT cycles and counts.
- `15` variants intentionally fault with `PRIMASK=1` to check whether
  configurable faults escalate to HardFault and whether `HFSR.FORCED`
  can be mistaken for a language error.
- The UART test needs a host sender; `host/uart_flood.py` waits for a
  target marker, sends 500 bytes and parses the completion line.
- The board was not reflashed for these tests; all probes ran as RAM
  images so the known-good `09_flash_info` stayed in flash.
- Repeated debugger resets left the I2C bus mid-transaction, so the
  flashed image needs a cold DBG-USB power cycle to boot cleanly.
