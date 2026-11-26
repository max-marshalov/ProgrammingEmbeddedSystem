# Reasoning notes

- Read-only OpenOCD identity is the first board action; it does not reset or
  program the target.
- Missing factory backup is a stop gate, not a reason to erase flash.
- T-13 uses only 3500/6436-byte probes before the 698158-byte Doom image.
- Three clean trials characterize this board/setup only; a second board is still
  required before relaxing the repository rule.
- Board observations must be operator-reported through `ask` because hardware
  actions are permissioned steps.
