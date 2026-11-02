# Reasoning

> **RECONSTRUCTED AFTER DATA LOSS — RE-VERIFY BEFORE USE.**
> The original session files were lost. The measurements below were
> recorded before the loss; they have not been repeated on the rebuilt
> tree. Treat every value as a lead, not as a fresh result.

- **MDIO before ping.** The runtime has no Ethernet driver, MAC/DMA
  setup or network stack. Reading the PHY over MDIO is the smallest
  test that separates "PHY is unpowered or held in reset" from "PHY is
  alive but the cable/link partner is wrong". It needs only GPIOA,
  GPIOC and the ETH MAC clock, not packet buffers.
- **Use the F4 MAC offsets.** `MACMIIAR` is at `0x40028010` and
  `MACMIIDR` at `0x40028014`; `0x04`/`0x08` are MACFFR/MACHTHR and
  return nonsense. The first attempt used the wrong offsets.
- **Clear the sticky reset flags.** `RCC_CSR` accumulates POR, BOR and
  pin-reset flags. To identify the latest reset, clear `RMVF`
  (`1 << 24`), issue the reset, then read the first matching flag.
- **A reset during an I2C transfer is not a clean reset.** If the core
  is reset while the I2C peripheral is mid-transaction, the next boot
  can report `i2c_init=2` and stop until the bus is recovered or the
  board is power-cycled. This is a runtime-recovery caveat, not an
  Ethernet fact.
- **The button already has an RC filter.** Earlier T-10 work measured
  R11=3 kΩ pull-up, R12=330 Ω series and C7=0.1 µF. A short repeat is
  enough to confirm the active level and edge count; no software
  debounce is needed on this board.

Confidence at reconstruction time:

- PHY identity and register values: high, but a single prior session;
- reset-cause bit: high for the observed sequence, not exhaustively
  repeated;
- button levels/edges: high, already independently covered by T-10.
