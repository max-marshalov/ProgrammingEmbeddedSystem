# Summary

## Outcome

T-15 is done. The keypad scan was corrected and cross-row triples read
without phantom bits. RTC drift over 120 s is about +205 ppm; alarm 0,
SRAM and EEPROM pass; VBAT is absent. The LSM9DS1 X/Y channels are
saturated while Z/gyro/mag respond, so T-16 was opened for a reference
sensor or replacement.

## Key numbers

| Test | Result |
|---|---|
| Keypad triples | `0+4+8=0x111`, `2+6+9=0x244`, `3+7+11=0x888` |
| Keypad hold id0 | 2 890 ms |
| RTC drift 120 s | +205.2 ppm, +17.73 s/day, SE 110.2 ppm |
| RTC alarm 0 | fired at +5 s |
| RTC SRAM/EEPROM | 0 mismatches, restore OK |
| VBAT | time lost after power cycle |
| IMU tilt | X/Y ±32764, Z/gyro/mag respond |

## Landed

- `src/probes/19_rtc_drift.c`, `25_rtc_misc.c`, `26_imu_orient.c`
- `host/rtc_drift.py`, `host/imu_stats.py`
- keypad scan fix and start-on-first-key probe
- HYPOTHESES HW25-HW32, README, KB section 12, R-RUNTIME-2,
  `specs/spec.md`, `TASKS.md`, `tasks/T-15.md`, `tasks/T-16.md`
- prompt archive m03224

## Open items

- T-16: known-good/replacement LSM9DS1.
- Long (10+ min) RTC drift run for a laboratory number.
- T-13 flash repeatability; `print`/`str` ABI; T-8/T-14 compiler.
