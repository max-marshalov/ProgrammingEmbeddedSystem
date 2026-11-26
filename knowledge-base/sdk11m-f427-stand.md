# Standalone SDK-1.1M with STM32F427VIT6

Facts measured on the real board with
`experiments/sdk11m-probe`, without cLab, HAL or libc. Each entry names
the probe or command that produced it. **Verified: stand** unless
marked otherwise. The board is not the F407 used by cLab; see the
identity entry.

## 1. Identity

| Item | Value | How |
|---|---|---|
| Debug ID | `DBGMCU_IDCODE = 0x20016419` | `00_identity` |
| DEV_ID | `0x419` (F42x/43x) | bits 11:0 |
| REV_ID | `0x2001` | bits 31:16 |
| Flash size | `0x0800` = 2048 KiB | `0x1FFF7A22` |
| Flash organisation | dual bank, 2 × 1 MiB | OpenOCD `Dual Bank 2048 kiB` |
| UID | `0x003b0029 0x3039510a 0x38303439` | `0x1FFF7A10..18` |
| Option word | `0x5510aaef` | `0x1FFFC000`, read only, not decoded |
| Factory image | 2,097,152 bytes, sha256 `847828ff99d899072a8c0e66bd7b53152edb39003f6ea6a0be0590fb9b60fbc5` | OpenOCD dump |
| Factory image used | last non-FF at `0x8487` (~34 KiB) | same dump |

The factory dump is outside the repository at
`/tmp/opencode/sdk11m-backup/factory-sdk11m.bin`. It is a backup, not
an artifact to commit.

## 2. Reset state

After a physical reset, with no loader:

| Register | Value | Meaning |
|---|---|---|
| `RCC_CR` | `0x00007883` | HSI on and ready, PLL off |
| `RCC_PLLCFGR` | `0x24003010` | reset value, PLL source HSI |
| `RCC_CFGR` | `0x00000000` | SWS=HSI, AHB/APB undivided |
| `FLASH_ACR` | `0x00000000` | 0 wait states |

`clock_hz()` returned 16,000,000. **Verified: stand**, probe
`00_identity` with `CLOCK=reset`.

This contradicts the cLab assumption of 25 MHz HSE (ADR-0002). The
standalone runtime must either stay at 16 MHz or configure the PLL; it
cannot reuse `BOARD_HCLK_HZ=25000000`.

## 3. PLL 168 MHz

`clock_pll168.c` starts HSE 25 MHz, waits for HSERDY, writes
`PLLCFGR = 0x04405419` (M=25, N=336, P=2, Q=4, SRC=HSE), sets
`FLASH_ACR = 0x00000705` (5 WS, PRFTEN, ICEN, DCEN), then
`CFGR = 0x0000940a` (SW=PLL, HPRE=/1, PPRE1=/4, PPRE2=/2).

Observed after lock:

| Register | Value |
|---|---|
| `RCC_CR` | `0x03037883` (HSEON+HSERDY, PLLON+PLLRDY) |
| `RCC_PLLCFGR` | `0x04405419` |
| `RCC_CFGR` | `0x0000940a` |
| `FLASH_ACR` | `0x00000705` |
| HCLK | 168,000,000 |
| APB1 | 42,000,000 |
| APB2 | 84,000,000 |

If HSE does not become ready, the code stays on HSI, leaves
`g_clock_fallback=1`, and all derived constants use 16 MHz. **Verified:
stand**, `01_clock_ab` with `CLOCK=pll168`.

## 4. Memory map

F427 SRAM is not the F407 map. All addresses below were written and
read back by `00_identity`:

| Region | Address | Size |
|---|---|---|
| SRAM1 | `0x20000000` | 112 KiB |
| SRAM2 | `0x2001C000` | 16 KiB |
| SRAM3 | `0x20020000` | 64 KiB (F42x/43x only) |
| SRAM total | `0x20000000` | 192 KiB |
| CCM | `0x10000000` | 64 KiB, CPU-only, not DMA-visible |
| Flash bank 1 | `0x08000000` | 1 MiB, sectors 0-11 |
| Flash bank 2 | `0x08100000` | 1 MiB, sectors 12-23 |

The stack top used by the probes is `0x20030000`. **Verified: stand.**

## 5. Flash profile

A `flash427` image with `clock_pll168` was programmed at `0x08000000`
with `program ... verify reset exit` and booted: UART printed the boot
line, the trace was written, `DONE code=0`. The image was 3500 bytes.
The vector table is at the start of flash and `VTOR` points to it.
**Verified: stand.**

The second bank at `0x08100000` accepted a 256-byte pattern with
`program ... verify`: OpenOCD reported `Programming Finished` and
`Verified OK`. The sector was not erased afterwards. This proves
programmability, not a linker/code placement strategy across the bank
boundary. **Verified: stand.**

## 6. UART6 console

USART6 is on PC6/PC7, AF8, 115200 8N1, 16× oversampling, and is wired
to the FT2232's second interface:

`/dev/serial/by-id/usb-LMT_Ltd._SDK_1.1M_Debugger-if01-port0`
(usually `ttyUSB1`). 512 bytes were sent and 512 received without loss
or corruption at both 16 and 168 MHz. **Verified: stand.**

The F4 USART register map is SR `0x00`, DR `0x04`, BRR `0x08`, CR1
`0x0C`, CR2 `0x10`, CR3 `0x14`; UE is CR1 bit 13. The F1/F7 map
(CR1 `0x00`, ISR `0x1C`, TDR `0x28`) hangs waiting for TXE. This was a
real bug in the first build.

## 7. Trace buffer

The standalone trace lives at `0x10000000` in CCM. Header is 32 bytes:
`magic=0x4C554348` ("LUCH"), `count`, `capacity=2048`, `crc`, `state`,
`reserved[3]`. Each entry is 16 bytes: `cycles`, `tag`, `a`, `b`.

CRC is the cLab variant: reflected polynomial `0xEDB88320`, XOR
`0xFFFFFFFF` after every byte, no final XOR. It covers the header with
`crc=0` plus `count` entries. `state=2` must be written **before** the
CRC; the first version wrote it after and the decoder reported
`stored=0x91fdf618 calc=0x6f70bc79 MISMATCH`. After the fix:
`crc=0xa219d3a9` OK, count 9/2048. **Verified: stand**, read through
gdb/OpenOCD and `host/decode_trace.py`.

## 8. DWARF

On a flash image built with `-g -gdwarf-4`:

* breakpoint on `probe_main` stopped at `src/probes/00_identity.c:52`;
* `info line` reported line 52;
* `next` stepped to the next source line;
* `print idcode` returned `0x20016419`;
* a breakpoint at `00_identity.c:73` fired.

`llvm-dwarfdump --debug-line` lists `src/`, `startup.c`, `clock.c`,
`00_identity.c` and code addresses at `0x0800...`. **Verified: stand.**

## 9. Faults and exceptions

| Event | Observation |
|---|---|
| `__luch_trap(20)` with gdb attached | stops at BKPT in `__luch_trap` with `R0=0x14`; UART `LANG_ERROR code=20`; no HardFault |
| `__luch_trap(20)` without gdb | `LANG_ERROR code=20 cfsr=00000000 hfsr=80000000`; `HFSR.DEBUGEVT` set, `HFSR.FORCED` not set; `luch_error_code=20` |
| read `0x80000000`, `0xFFFFFFF0`, `0x60000000` | returns 0, no fault |
| read `0xE0100000` | returns `0x20030000`, no fault |
| read `0x08200000` | `BUSFAULT`, `CFSR=0x00008200` (PRECISERR+BFARVALID), `HFSR=0`, `BFAR=0x08200000` |
| read `0x20000001` as u32 | `USAGEFAULT`, `CFSR=0x01000000` (UNALIGNED), `luch_error_code=0`, no BKPT |

The language-error path does not rely on a particular HFSR bit: the
standalone board sets `HFSR.DEBUGEVT`, while the cLab card reports
`HFSR.FORCED`. `luch_error_code` and `R0` are the discriminator. A
plain NRST does not clear `DHCSR.C_DEBUGEN`; clearing it with
`DHCSR=0xA05F0000` and detaching is enough to run the path without a
debugger.

Consequence for R17: "invalid address" cannot be implemented as "any
read outside the map faults". Several unmapped reads return data. A
range check or MPU is required if the runtime must reject them, and the
fault probe should use `0x08200000`, which does fault.

## 10. Interrupts

PC15 is EXTI15, `EXTI15_10_IRQn=40`, NVIC `ISER1` bit 8. A software
trigger through `EXTI_SWIER` reached `EXTI15_10_IRQHandler` once; UART
printed `BUTTON idr=1`, `IRQ count=1`. **Verified: stand**, probe
`05_irq_sw`.

The physical button is on the side panel next to the LEDs (not the
front-panel RESET and not the 3×4 keypad). `06_button` measured:
idle `PC15=1`, press `0`, release `1`; four presses (three short, one
2.823 s hold) produced exactly eight EXTI edges, two per press, with no
bounce. The board has R11 = 3 kΩ pull-up, R12 = 330 Ω series and
C7 = 0.1 µF, giving roughly 30 µs on press and 333 µs on release, so
software debounce is unnecessary here; 10–20 ms remains the portable
default. The ISR records only `DWT_CYCCNT` and the level, never prints.

The vector table has 16 system entries plus IRQ0..IRQ81; IRQ40 is the
only non-default external handler wired in the probe.

## 11. OpenOCD adapter

FT2232 `0403:6010`, JTAG, CPU IDCODE `0x4ba00477`, Cortex-M4 r0p1,
6 hardware breakpoints, 4 watchpoints. `reset_config srst_only
srst_nogate`; `connect_assert_srst` caused `Invalid ACK` and was
removed.

The adapter is stable at **500 kHz**. At 2 MHz the first flash write
sometimes succeeded, then `Invalid ACK (6) in DAP response` and
`Failed to write memory at 0x20004048` appeared; 1 MHz was also
unstable; 500/250/100 kHz worked. **Verified: stand, this board and
adapter.**

Flash programming is not reliably repeatable within one power session.
On 2026-10-30, after one successful `00_identity` program at 500 kHz,
the next program (`08_oled`, 6492 bytes) failed during sector erase
with `Invalid ACK (0)` and `Failed to read memory at 0x40023c10`;
the first 3500 bytes of flash then read as all `0xFF`. The target
still answered JTAG, but the flash algorithm could not be loaded
(`Failed to write memory at 0x20004048`). A cold power cycle of the
DBG USB restored programmability; `00_identity` was written and its
first 3500 bytes matched sha256
`9362541283af4d335b8b6aac20055d918f845a3c474f69dc6d2051a0630f9b14`.
Practical rule: at most one flash program per cold boot, verify the
image, and keep `00_identity` available for recovery. **Verified:
stand**, 2026-10-30.

On 2026-11-26 a fresh board session reproduced the algorithm-load failure
before any flash write: two cold-boot attempts with the normal 500 kHz config
reported `Invalid ACK (0) in DAP response` and
`Failed to write memory at 0x20004048`; readback was all `0xFF`. A third cold
boot succeeded with `openocd/sdk11m-f427-safe-flash.cfg` (100 kHz,
reset-start/reset-init overrides, `work-area-size 0`). The config falls back
to single memory accesses and verified the 3500-byte `00_identity` image.
UART then reported PLL 168 MHz, `DEV_ID=0x419`, 2048 KiB flash, all memory
tests OK and `DONE code=0`; PC was `0x080005a2`, MSP `0x20030000`.
**Verified: stand, 2026-11-26 session.**

That session's UID was `003a00313039510a38303439`, different from the earlier
stand UID `003b00293039510a38303439`. Board-specific observations and backups
must therefore be keyed by UID, not assumed to describe one physical board.

The rule was then validated on `09_flash_info`: after a cold boot one
`program ... verify reset exit` succeeded, and reading 6428 bytes back
matched `image.bin` (sha256
`a23b0ce3834dfabc4835248f4d81a5ddebfe8e85f24521dec1a2d094d67f4d5f`).
The image boots from flash, initializes I2C1/OLED itself, prints
`FLASH_INFO ready hz=168000000 apb1=42000000`, and shows
`LUCH FLASH / F427 168 MHZ / FLASH PROFILE / RESET POR`.

A reset-cause check cleared `RCC_CSR` (`RMVF`, bit 24), then issued an
SRST reset: `CSR` became `0x04000000` (PINRSTF) and the image printed
`FLASH_INFO reset=NRST`. The sticky flags must be cleared explicitly;
otherwise `PORRSTF`/`PINRSTF` from earlier resets remain and the first
matching bit wins. When the reset happened while 09 was in an I2C
transaction, the next boot printed `i2c_init=2` and `FAIL code=1`
until a power cycle; this is the same bus-stuck class as the RAM-probe
resets.

## 12. I2C1, OLED, keypad, RTC and IMU

I2C1 uses PB8/PB9 in AF4 with external 10 kΩ pull-ups. A 100 kHz
scan found seven ACK addresses: `0x1C`, `0x3C`, `0x57`, `0x6A`,
`0x6F`, `0x70`, `0x71`. `0x3C` is the SSD1306 OLED; `0x70` and
`0x71` are the two PCA9538 expanders; `0x6A` is the LSM9DS1
accelerometer/gyroscope (`WHO_AM_I=0x68`); `0x1C` is its
magnetometer (`WHO_AM_I_M=0x3D`); `0x6F` is the MCP79411
RTCC/SRAM; `0x57` is the MCP79411 EEPROM. The EEPROM bytes
`0xF0..0xF7` are `ff ff 54 10 ec b3 77 90`, giving EUI-48
`54:10:ec:b3:77:90`. PCA9538 `0x70` read back as `config=0xFE`,
`input=0xFD` after the OLED probe; `0x71` initially had
`config=0xFF`, `input=0x70`. **Verified: stand**, probes
`07_i2c_scan`/`16_i2c_map`.

The OLED reset is PCA9538 `0x70` output P0, active low. The SSD1306
initialises with the vendor sequence and displays all-off, all-on,
checkerboard and text; the text orientation is normal with `A1`/`C8`.
A full 128×64 frame takes **94 ms at 100 kHz** and **23 ms at
400 kHz**; five consecutive 400 kHz frames completed without
NACK/timeout. 100 kHz is the safe default because the board's 10 kΩ
pull-ups leave limited margin at 400 kHz. **Verified: stand**, probe
`08_oled`, user confirmed readable `LUCH / F427 / I2C OK / 128X64`.

### Keypad

The 4×3 keypad sits behind PCA9538 `0x71`: rows P0–P3, columns
P4–P6 are pulled-up inputs, active low. For each row the selected
line is an output driven low and the other rows are inputs (high-Z),
matching the SDK-1.1M manual; config is
`0xF0 | (0x0F & ~(1<<row))`, output `0x00`, then the columns are
read and config/output are restored to `0xF0`/`0x0F`. The earlier
all-rows-output variant masked a third key. `key id = row*3+col`
(0–11). A 20 s probe registered all 12 keys, one `down` and one `up`
per press, with no bounce; a hold lasted 2 696 ms. After the scan
fix, three keys in different rows read exactly: `0+4+8` → `0x111`,
`2+6+9` → `0x244`, `3+7+11` → `0x888`, with no phantom bits. The
operator order implies rows 0–2 = top, 3–5 = second, 6–8 = third,
9–11 = bottom; the physical legends were not independently checked.
**Verified: stand**, probe `17_keypad`.

### RTC

MCP79411 is at `0x6F` (RTCC/SRAM) and `0x57` (EEPROM). Registers
`0x00..0x06` hold BCD seconds/minutes/hours/weekday/date/month/year;
`0x07` is control. The RTC was started with `ST=1` and then read
back `12:03:32` → `12:03:33`, date `30.10.2026`, weekday 5
(`ST=1`, `OSCRUN=1`, `VBATEN=0`, `PWRFAIL=0`). The first start
reported a false timeout because `OSCRUN` needed longer; the timeout
is now 1000 ms and an already-running clock is preserved. A 120 s
drift run at 400 kHz (`19_rtc_drift`, DWT interval per second
change) measured **+205 ppm** (`+17.73 s/day`), standard error
~110 ppm; this is an estimate, not a lab-grade measurement. Alarm 0
(+5 s), 64-byte SRAM `0x20..0x5F` and EEPROM `0x57` write/read/
restore all passed (`25_rtc_misc`). Without VBAT the time is lost on
power removal: the RTC read `12:00:01` after a power cycle.
**Verified: stand**, probes `18_rtc`, `19_rtc_drift`, `25_rtc_misc`.

### IMU

LSM9DS1 is at `0x6A` (accelerometer/gyroscope, `WHO_AM_I=0x68`)
and `0x1C` (magnetometer, `WHO_AM_I_M=0x3D`). Configuration writes
read back correctly; gyro and magnetometer values are plausible.
The accelerometer reports an unphysical vector of about
`(4.08, -1.30, -0.88) g` on a stationary board. Changing the full
scale to ±8 g and ±16 g scales the raw values as expected, so the
bus, register map and range control are correct; the fault is in the
sensor or its mounting. With the board tilted, X/Y remain at
`+32764/-32764` (full scale ±2 g) while Z, gyro and magnetometer
respond (`21_imu_stream`). X/Y are therefore saturated or carry a
large offset; this channel must not be used as a gravity reference
until a known-good board or replacement sensor is tested.
**Verified: stand**, probes `20_imu_id`, `21_imu_stream`,
`22_imu_regs`, `23_imu_fs`.

### Shared bus

`24_bus_mix` alternates a full 128×64 OLED frame at 100 kHz with a
keypad scan 20 times: 0 errors, 333 230 272 cycles (~1.98 s, ~99 ms
per cycle). Repeated-start and ACK recovery work with both devices
active. **Verified: stand**, probe `24_bus_mix`.

## 13. Critical sections (`@critical` C-model)

Probes 10-15 model the future `@critical` with `mrs primask` /
`cpsid i` / `msr primask`; this is a C model, not compiler-emitted
code. On the F427 at 168 MHz:

- PRIMASK nesting is `0 -> 1 -> 1 -> 1 -> 0`; entering while already
  masked reads 1, and every modelled exit (`normal`, `return`,
  `break`, `continue`, nested break) restores 0.
- EXTI15 software trigger reaches the ISR after **62 cycles** without
  a mask. A 1 ms mask holds it for 168 155 cycles; the ISR runs
  168 204 cycles after the trigger. Nested entry does not unmask, and
  two triggers under a mask collapse to one pending bit.
- With SysTick at 1 ms, 100 ms without a mask gives 100 ticks; a
  23 ms mask gives 78, a 94 ms mask gives 7. `g_systick_ticks` is not
  monotonic inside a section. `delay_ms(50)` still takes
  8 400 794 cycles because it polls `COUNTFLAG`; DWT keeps running.
- USART6 at 115200: a 1 ms mask followed by a 100 ms drain reads all
  500 bytes (`SR=0xC0`); a 200 ms mask leaves 1 byte and sets `ORE`
  (`SR=0xF8`). One byte is 86.8 µs, so an OLED frame (23 ms at
  400 kHz) is about 265 byte times and cannot be wrapped in a
  critical section without DMA or a ring buffer.
- BusFault at `0x08200000` and UsageFault at `0x20000001` inside the
  mask become **HardFault** with `HFSR.FORCED=0x40000000`;
  `CFSR=0x00008200` / `0x01000000` keeps the original class, and
  `luch_error_code=0`. `FORCED` is therefore not a language-error
  marker; `luch_error_code`/R0 is.
- `@trap` inside the mask with a debugger stops at BKPT with
  `R0=20`, `PRIMASK=1`, UART `LANG_ERROR code=20`; the trace CRC is
  valid. The handler can print with PRIMASK=1 because it polls UART.

**Verified: stand**, probes `10_critical_state`, `11_critical_exit`,
`12_critical_irq`, `13_critical_time`, `14_critical_uart`,
`15a_critical_bus`, `15b_critical_unaligned`, `15c_critical_trap`.
Compiler codegen is not verified; see T-14.

## 14. Ethernet PHY (MDIO liveness)

The SDK-1.1M RJ-45 is Ethernet 10/100 with a KSZ8081 PHY, not RS-485.
A quick MDIO test enabled GPIOA/GPIOC and the ETH MAC clock, set
PA2=MDIO and PC1=MDC to AF11, and read the PHY registers. The correct
F4 MAC offsets are `MACMIIAR=0x40028010` and `MACMIIDR=0x40028014`
(not `0x04`/`0x08`, which are MACFFR/MACHTHR).

- PHY address 1 (per the manual) answered; address 0 also answered in
  the scan, so the strap/alias needs a note for the driver.
- `PHYID1=0x0022`, `PHYID2=0x1561` — KSZ8081 family.
- `BCR=0x3000`, advertised `0x81E1`.
- `BSR=0x7849`: link bit 2 is clear, autoneg-complete bit 5 is clear;
  link-partner ability `reg5=0x0000`.
- RJ-45 link LEDs were off. The PHY is powered and MDIO is alive, so
  the failure is in the cable/link partner, not PHY power/reset. No
  ping/raw-frame test was attempted: the runtime has no Ethernet
  driver or stack.

**Verified: stand, 2026-10-30**, GDB/OpenOCD register access only; no
flash writes.

## 15. What is inferred, not measured

* Code placement in the second flash bank and erasing sectors 12-23;
  only a 256-byte pattern was programmed.
* 180 MHz and overdrive; only 168 MHz was measured.
* F407 standalone behaviour; the F407 is the cLab reference, not this
  board.
* RDP level and option-byte decoding; the option word was read but not
  interpreted, and nothing was written.
* Flash endurance and retention.
* Power consumption and temperature at 168 MHz.
* Long-run I2C stability at 400 kHz with other devices active.
* Exact physical keypad legends; the electrical ids 0–11 and
  cross-row three-key masks are measured, but the printed labels were
  not independently checked.
* MCP79411 long-term drift: only a 120 s estimate (+205 ppm,
  ~110 ppm standard error) exists; a 10-minute or longer run is
  needed for a laboratory number.
* The LSM9DS1 accelerometer root cause: X/Y saturation is measured,
  but a known-good board or replacement sensor has not been tested;
  root cause is still sensor-level.
* `@critical` compiler codegen: exact one-restore paths, barriers at
  `-O2`, tail calls, effect analysis for callees, and the non-volatile
  static guarantee (T-14). Only the C-model hardware semantics are
  measured.

## 16. Safe block-write flash work area (2026-11-26)

The normal 500 kHz OpenOCD config failed before programming while loading the
flash algorithm at `0x20004048` (`Invalid ACK (0) in DAP response`). The
100 kHz `work-area-size 0` recovery path worked but cannot use block writes.

`experiments/sdk11m-probe/openocd/sdk11m-f427-safe-workarea.cfg` keeps the
100 kHz reset overrides and uses a 0x1000-byte work area at SRAM1
`0x20008000`, with backup disabled. On the connected Type 427 board:

- `00_identity` 3500 B: program/verify 3 s, readback 4.85 s, hash PASS.
- Doom combined 698158 B: program/verify 126 s, readback 214.34 s,
  byte-for-byte and SHA-256 PASS.
- Doom manual 20 s: state1/error0, 57 frames, 2.823 FPS, I2C 100 kHz after one
  NACK, render231.66 ms, flush97.55 ms.

Raw logs: `tmp/manual-run/20261126T173655/18-workarea-test/`,
`19-doom-flash-fast/`, `20-manual/`. This measurement is specific to the
observed UID `003a00313039510a38303439`; it does not establish behaviour for
every SDK-1.1M board.
