# Spec analysis

## Relevant contract

- R-DOOM-1 keeps 128×64 1-bit output, original maps/gameplay and resource limits.
- Target acceptance remains 15–24 fps at 400 kHz, minimum 10 fps, measured on
  SDK-1.1M.
- QEMU is reproducible functional verification, not display/timing proof.

## Planned acceptance

- Deterministic TCG counters and machine-readable reports.
- Exact frame/state equality before and after every accepted optimization.
- Four reference cameras, live-door golden frame, deterministic repeat,
  QEMU/host equality and two-level walkthrough remain green.
- Full rendered E1M1→E1M2 route is checked through `probe_stream`.
- Firmware ≤ `0x40000`; data+bss < 192 KiB; combined image remains valid.

## Non-goals

- No visual/gameplay/fixed-timestep changes.
- No cycle-accurate simulator or I2C/OLED optimization.
- No board FPS claim until hardware capture is repeated.
