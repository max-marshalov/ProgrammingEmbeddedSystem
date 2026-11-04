# Summary

> **RECONSTRUCTED AFTER DATA LOSS — RE-VERIFY BEFORE USE.**
> The original session files and raw logs were lost. This is a
> reconstruction from surviving summaries, `HYPOTHESES` HW33, KB
> section 14 and the experiment README. The values below were recorded
> before the loss and have **not** been re-measured on the rebuilt tree.

## What was checked

A short bench session after T-15, with the board still running the
known-good `09_flash_info` image:

1. Whether the on-board KSZ8081 PHY is alive over MDIO.
2. Which reset source `RCC_CSR` reports after a debugger SRST.
3. A repeat of the PC15 button level/edge test.

No runtime code was added, no flash image was written, and `docs/` was
not touched.

## Recorded facts

| Item | Value | Confidence / note |
|---|---|---|
| PHY ID | `0x0022:0x1561` (KSZ8081) | single prior session |
| PHY control | `BCR=0x3000` | single prior session |
| PHY status | `BSR=0x7849`; link bit 2 and autoneg-complete bit 5 clear | link partner absent or cable/partner fault |
| PHY advertised | `0x81E1` | single prior session |
| Link partner ability | `0x0000` | no partner response |
| MDIO registers (F4) | `MACMIIAR=0x40028010`, `MACMIIDR=0x40028014` | confirmed against the F4 map |
| Reset flags before | `RCC_CSR=0x0e000000` (sticky POR/BOR/PIN) | accumulated |
| Reset flags after clear+SRST | `0x04000000` (`PINRSTF`) | observed once |
| 09 reset line | `FLASH_INFO reset=NRST` | consistent with `PINRSTF` |
| Button idle/press/release | `1 / 0 / 1` | active low |
| Button edges | two events per press, no bounce | short repeat; T-10 has the full result |
| Reset during I2C | next boot `i2c_init=2`, `FAIL code=1` until power cycle | bus stuck mid-transaction |

### Interpretation

- The PHY answers MDIO, so it is powered and not held in reset. The
  missing link is in the cable, magnetics, connector or link partner,
  not in PHY power/reset.
- The MAC/DMA packet path and a network stack were never exercised.
  Do not describe this as an Ethernet driver result.
- A reset during an I2C transfer can leave the bus wedged across the
  reset; recovery needs a bus-recovery path or a power cycle. This is
  a T-13/runtime-recovery concern.

## Re-verification required

Run these on the next board session and update the KB/HYPOTHESES first;
do not silently rewrite this memory file.

1. **MDIO**: enable GPIOA/GPIOC and ETHMAC, configure PA2=MDIO,
   PC1=MDC AF11, read `MACMIIAR`/`MACMIIDR` at the correct F4 offsets.
   Expect `PHYID=0x0022:0x1561`; then check `BSR` with a known-good
   cable and link partner.
2. **Reset cause**: read and clear `RCC_CSR` with `RMVF=1<<24`, issue
   SRST, read the first set flag; repeat 2–3 times. Confirm `PINRSTF`
   and the 09 `reset=` line.
3. **I2C reset**: reset while an I2C transaction is in flight; confirm
   `i2c_init=2` and test whether bus recovery clears it without a
   power cycle.
4. **Button**: run `06_button`, 10 presses; expect idle 1, press 0,
   release 1 and two EXTI edges per press.
5. Cross-check with `experiments/sdk11m-probe/MANUAL_RUN.md` and
   `tasks/T-17.md`; record new values with date and log path.

## Related

- `experiments/sdk11m-probe/HYPOTHESES.md` HW33
- `knowledge-base/sdk11m-f427-stand.md` section 14
- `experiments/sdk11m-probe/README.md` Ethernet row
- `experiments/sdk11m-probe/MANUAL_RUN.md`
- `tasks/T-17.md`
