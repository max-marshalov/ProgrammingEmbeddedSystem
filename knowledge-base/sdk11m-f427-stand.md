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

## 12. What is inferred, not measured

* Code placement in the second flash bank and erasing sectors 12-23;
  only a 256-byte pattern was programmed.
* 180 MHz and overdrive; only 168 MHz was measured.
* F407 standalone behaviour; the F407 is the cLab reference, not this
  board.
* RDP level and option-byte decoding; the option word was read but not
  interpreted, and nothing was written.
* Flash endurance and retention.
* Power consumption and temperature at 168 MHz.
* BKPT escalation with no debugger on standalone.
