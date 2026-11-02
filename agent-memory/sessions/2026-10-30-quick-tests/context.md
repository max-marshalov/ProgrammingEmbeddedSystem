# Context

> **RECONSTRUCTED AFTER DATA LOSS — RE-VERIFY BEFORE USE.**
> The original session files were lost. This reconstruction is based on
> the surviving transcript summaries, `HYPOTHESES` HW33, KB section 14
> and the experiment README. None of these values has been re-measured
> since the working tree was rebuilt.

The quick checks were run late on 2026-10-30, after T-15 was closed and
shortly before the board became unavailable. The user connected a
twisted-pair RJ-45 device and asked for a fast set of checks that did
not need a new driver.

Three checks were in scope:

- MDIO liveness of the on-board KSZ8081 Ethernet PHY;
- the reset cause reported by `RCC_CSR`, including the effect of a
  reset during an I2C transaction;
- a short repeat of the physical PC15 button test.

No new runtime code was added for these checks, no flash image was
written, and the known-good `09_flash_info` image stayed in flash.
`docs/` was not edited.

Sources used for this reconstruction:

- `experiments/sdk11m-probe/HYPOTHESES.md` HW33;
- `knowledge-base/sdk11m-f427-stand.md` section 14;
- `experiments/sdk11m-probe/README.md` Ethernet row and next steps;
- the surviving transcript summary for the quick-test session.

The raw UART/OpenOCD logs from the original session are not available.
