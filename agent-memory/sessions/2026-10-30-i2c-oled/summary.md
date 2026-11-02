# Summary

## Outcome

The standalone F427 now has a working I2C1/OLED path and a minimal
flash image that initializes the display and shows information without
cLab, HAL or libc. The flash-programming limitation is measured and
documented; a repeat of the flash write is not safe in one power
session.

**Landed**

- `experiments/sdk11m-probe/include/{i2c1,oled,pca9538}.h`
- `experiments/sdk11m-probe/src/{i2c1,oled,pca9538}.c`
- `src/probes/07_i2c_scan.c`, `08_oled.c`, `09_flash_info.c`
- `include/board.h` (I2C, PCA9538, RCC_CSR), `include/trace.h`, `Makefile`
- `host/run_ram.sh` CCM dump fix
- `HYPOTHESES.md` HW15-HW18, `README.md`, KB card, R-RUNTIME-2,
  `specs/spec.md`
- `tasks/T-11.md` (done), `T-12.md` (backlog), `T-13.md` (backlog)
- `prompts/2026-10-30.md` and the router row

## Key numbers

| Fact | Value |
|---|---|
| I2C scan | `0x1C`, `0x3C`, `0x57`, `0x6A`, `0x6F`, `0x70`, `0x71` |
| OLED frame | 94 ms at 100 kHz; 23 ms at 400 kHz |
| 400 kHz stress | 5 frames, no NACK/timeout |
| Flash image | 6428 bytes |
| Flash image sha256 | `a23b0ce3834dfabc4835248f4d81a5ddebfe8e85f24521dec1a2d094d67f4d5f` |
| Boot log | `FLASH_INFO ready hz=168000000 apb1=42000000` |

## What changed in the model

1. **The OLED is self-contained on I2C1.** Reset is P0 of PCA9538
   `0x70`; the display works at 100 kHz with the vendor init sequence.
2. **The flash profile can initialize a peripheral by itself.** The
   image boots from `0x08000000`, sets up PLL/I2C/OLED and prints over
   UART without a debugger.
3. **Flash programming is one-shot per cold boot.** A second operation
   can leave `FLASH_CR.SER` set and flash erased; cold DBG USB power
   cycle recovers it.
4. **`RESET` on the OLED is sticky.** `RCC_CSR` is not cleared, so the
   line shows accumulated flags; documented as an image limitation.

## Lessons

- Scan the bus before debugging a device driver; the addresses are
  evidence, not assumptions.
- A static first frame is a better flash smoke test than a test
  pattern sequence: less traffic, less current, easier visual check.
- When a failure occurs before the image runs, suspect the transport
  and target state, not the image.
- Keep a known-good recovery image and verify readback by sha256.

## Open items

- T-12: keypad `0x71`, RTC `0x57`, IMU `0x6A`, unknown `0x1C`/`0x6F`.
- T-13: repeatable flash programming and the safe wrapper.
- `print`/`str` ABI remains undecided.
