# Context

## Objective

Continue the standalone SDK-1.1M F427 bring-up beyond identity, clocks,
UART and faults: prove the I2C1 bus, bring up the SSD1306 OLED, and
land a minimal flash image that initializes the display and shows
useful information without cLab, HAL or libc.

## What the work was

- `07_i2c_scan` — scan `0x08..0x77`, confirm OLED and both PCA9538
  expanders.
- `i2c1.c`, `pca9538.c`, `oled.c` — polled 100/400 kHz master, reset
  through PCA9538 P0, 128×64 framebuffer and 5×7 text.
- `08_oled` — all-off/all-on/checkerboard/text, frame timing at 100 and
  400 kHz.
- `09_flash_info` — minimal flash image: OLED shows `LUCH FLASH /
  F427 168 MHZ / FLASH PROFILE / RESET <cause>`, LED1 heartbeat.
- Flash reliability run: one successful `09_flash_info` program after
  a cold boot, `verify` OK, readback sha256 match.

## Board facts

- I2C1: PB8/PB9, AF4, external 10 kΩ pull-ups.
- Scan found `0x1C`, `0x3C`, `0x57`, `0x6A`, `0x6F`, `0x70`, `0x71`.
- OLED SSD1306 at `0x3C`; reset through PCA9538 `0x70` output P0,
  active low.
- Keypad PCA9538 `0x71`; MCP79411 likely `0x57`; LSM9DS1 likely
  `0x6A`; `0x1C` and `0x6F` unidentified.
- Full 128×64 frame: 94 ms at 100 kHz, 23 ms at 400 kHz; five 400 kHz
  frames clean.
- OpenOCD 0.12.0 at 500 kHz. Cold power cycle of DBG USB is required
  between flash operations; a second operation can wedge the erase.

## Repo facts

- `docs/` is human-only; the user changed `docs/stdlib_spec.md` and
  `docs/language_spec.md`, but the agent did not edit them.
- Generated layer: `experiments/`, `specs/`, `knowledge-base/`,
  `tasks/`, `agent-memory/`, `prompts/`.
- Current flash image: `09_flash_info`, 6428 bytes, sha256
  `a23b0ce3834dfabc4835248f4d81a5ddebfe8e85f24521dec1a2d094d67f4d5f`.
- Factory backup remains at `/tmp/opencode/sdk11m-backup/`.

## Constraints

- No second flash operation in one power session.
- Do not write option bytes.
- No HAL, no libc.
- Keep the cLab contract valid; this is the standalone profile.
- Comments and docs in Russian.

## Paths

- `experiments/sdk11m-probe/`
- `experiments/sdk11m-probe/src/probes/07_i2c_scan.c`
- `experiments/sdk11m-probe/src/probes/08_oled.c`
- `experiments/sdk11m-probe/src/probes/09_flash_info.c`
- `specs/2026-10-29-standalone-f427.md`
- `knowledge-base/sdk11m-f427-stand.md`
- `tasks/T-11.md`, `T-12.md`, `T-13.md`
