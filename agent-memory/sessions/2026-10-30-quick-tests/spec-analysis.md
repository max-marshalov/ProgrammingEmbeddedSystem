# Spec analysis

> **RECONSTRUCTED AFTER DATA LOSS — RE-VERIFY BEFORE USE.**
> The original session files were lost. This analysis records what the
> session concluded at the time; it is not a new verification.

- **Ethernet is outside R-RUNTIME-2.** The PHY liveness check does not
  add a driver, MAC/DMA setup, packet path or network stack. It is a
  board-level fact for the KB and HYPOTHESES, not a runtime requirement.
  Do not extend `specs/spec.md` with it until a driver task exists.
- **Reset-cause is diagnostic.** `PINRSTF` and the `RCC_CSR` clear
  sequence belong in the bench notes and KB. The 09 image currently
  shows sticky flags because it does not clear `RMVF`; that limitation
  is already documented.
- **Reset during I2C is a recovery issue.** The `i2c_init=2` state
  after a mid-transaction reset belongs to T-13 (repeatable flash and
  recovery) and to the runtime bus-recovery path, not to T-10.
- **Button is already covered.** T-10 measured the active-low PC15
  input, the RC filter and the EXTI edge count. The quick repetition
  adds no new requirement.
- **R20 / `print` / `str` were untouched.** The stdlib mismatch and the
  `print` ABI remain open items independent of these checks.

Promotion rule: these facts may stay in the KB and HYPOTHESES, but the
memory session itself is marked reconstructed. If a later measurement
contradicts a value, fix the KB/HYPOTHESES first and treat this session
as historical context.
