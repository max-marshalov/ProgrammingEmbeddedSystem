# Reasoning

- The keypad initially used all rows as outputs. The SDK-1.1M manual
  requires the selected row to be an output low and the other rows to
  be high-Z inputs; the all-output variant masked a third key. After
  the fix, cross-row triples read exactly.
- RTC drift was measured by polling the seconds register every 1 ms at
  400 kHz and timestamping transitions with DWT. A 120 s run gives a
  useful but noisy estimate; the standard error is about 110 ppm.
- The IMU orientation test initially produced no change because the
  board was not moved. A second run with an explicit tilt instruction
  showed Z/gyro/mag responding while X/Y stayed at full scale. This is
  a sensor-channel fault or large offset, not bus/config.
- No flash writes were needed; the known-good 09 image stayed in flash.
