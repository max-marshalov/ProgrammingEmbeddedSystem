# Specification analysis

- Spec: R-DOOM-1.
- Required sequence: read-only identity → `00_identity` → T-13 → RAM keypad/bus
  probes → combined Doom → manual/autopilot captures → warm reset/recovery.
- Board acceptance: OLED orientation/stability, all 12 keys and multi-touch,
  zero I2C errors at 400 kHz, 15–24 FPS target and 10 FPS minimum.
- Autopilot success: state 2, error 0, route_done 1, completed 1/2.
- Non-goal in this phase: fixed 35 Hz simulation changes and cLab fallback.
