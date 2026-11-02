# Spec analysis

## Requirement

R-RUNTIME-2 extends the standalone F427 evidence. This session adds
the I2C1/OLED result and a flash image that proves the runtime can
initialize a peripheral and display information without a loader.

## Chosen scope

- One bus scan, not a full device bring-up: keypad, RTC and IMU remain
  T-12.
- One OLED driver with a small ASCII font, no graphics library.
- 100 kHz default; 400 kHz measured but not the default.
- One minimal flash image; not a general application framework.
- No `print` ABI decision; the OLED probe uses the existing
  NUL-terminated runtime strings.

## Non-goals

- Editing `docs/`. The user's stdlib/string changes are input, not
  agent output.
- Keypad/RTC/IMU register maps (T-12).
- Flash endurance, RDP decoding, option-byte writes.
- Second-bank code placement.

## Acceptance criteria

- Scanner finds OLED `0x3C` and PCA9538 `0x70`/`0x71`.
- OLED reset through P0 works; text orientation is normal.
- Full frame timing is measured at 100 and 400 kHz.
- Flash image builds, programs once after cold boot, verifies by
  readback, and boots without a debugger.
- Results are recorded in HYPOTHESES, the knowledge card and the spec.

## Result against the criteria

All criteria are met. The scanner also found `0x1C`, `0x57`, `0x6A`
and `0x6F`; `0x57`/`0x6A` match the RTC/IMU datasheets. The OLED
frame is 94 ms at 100 kHz and 23 ms at 400 kHz. `09_flash_info` is
6428 bytes; one cold-boot program verified and the readback matched
the image.

## Open questions

- Why does a second flash operation wedge the controller?
- Are `0x1C` and `0x6F` additional board devices or aliases?
- What `print` signature will replace the NUL-terminated probe
  strings once `str` is a `{ptr,len}` descriptor?
- Can 400 kHz be used reliably with all I2C devices active?
