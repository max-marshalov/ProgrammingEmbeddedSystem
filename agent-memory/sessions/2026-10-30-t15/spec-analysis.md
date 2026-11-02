# Spec analysis

- R-RUNTIME-2 now records the keypad scan rule, cross-row masks, RTC
  drift estimate, alarm/SRAM/EEPROM results, VBAT loss and the IMU
  saturation.
- T-15 is done with the user-approved 120 s drift interval; the
  original 10-minute DoD was relaxed and recorded.
- T-16 remains open for a known-good/replacement LSM9DS1; the
  accelerometer cannot be a gravity reference as-is.
- `docs/` still has the R20 vs stdlib mismatch and the `print` ABI is
  unresolved; neither was changed in this session.
