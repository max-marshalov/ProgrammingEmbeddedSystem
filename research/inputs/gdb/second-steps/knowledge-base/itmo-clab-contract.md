# ITMO CLAB contract

What the ITMO CLAB loading service requires of an image, measured rather
than read off the vendor SDK.

**Source revision.** `docs/vendor/SDK_cLAB` at `430df58`. Line numbers
below are valid for that revision.

**How verified.** Two environments, distinguished throughout. **Stand**
means the physical SDK-1.1M through the web interface: about one upload
per question, so it is slow and authoritative. **QEMU** means
`qemu-system-arm` machine `netduinoplus2` with the CCM dumped and
decoded, which is free and fast but does not model the DWT, the GPIO
ports or the RCC block. Anything QEMU cannot model is marked, and those
items were settled on the stand.

The verification log, including the hypotheses that failed, is
`experiments/clab-probe/HYPOTHESES.md`. This page keeps only what
survived.

---

## 1. Load address and the first two words

| Item | Value | Source | Verified |
|---|---|---|---|
| Load address | `0x2000D000` | `system_stm32f4xx.c:92-93` (`VECT_TAB_SRAM`, `VECT_TAB_OFFSET 0xD000`), set into `SCB->VTOR` at line 163 | Stand |
| RAM window | 76 KB | derived from the load address and the F407 SRAM map | QEMU |
| First word | `SP` = top of the window | image inspection | Stand |
| Second word | `PC` with the Thumb bit set | image inspection | Stand |
| Vector table | first in the image | `VTOR` relocation requires it | Stand |

`VTOR` after reset reads `0`, which aliases into flash on the F407, so a
RAM image must relocate it itself. Measured `VTOR = 536924160`
(`0x2000D000`), with 101 SysTick interrupts in 100 ms at a 1 ms period,
confirming that handlers are reached through the relocated table.

## 2. Buffer map

All addresses fixed by `Core/Inc/trace.h:27-31`.

| Address | Contents |
|---|---|
| `0x10000000` | CRC32, u32 |
| `0x10000004` | `traceinfo`: `tracelog_size`, `printlog_size`, `dumpbuf_size`, `task_id`, four u32 (`trace.h:52-55`) |
| `0x10000014` | `tracelog[]`, records of `{u32 timecode, u32 eventcode}` |
| `0x10005000` | print frames, `[u32 µs][u8 len][bytes]` |
| `0x1000A000` | dump frames, `[u32 µs][u16 size][bytes]` |

`tracelog_size` and `printlog_size` are in **bytes**; each trace record
is 8 bytes. Addresses are identical in all three link profiles, so the
trace code is shared and only `ORIGIN` differs.

`task_id` is not written by `MX_TRACE_Init` and is not checked by the
service: no probe ever wrote it and every one ran. **Verified: stand.**

## 3. Checksum

This is not a standard CRC-32, and getting it wrong is the failure that
masks everything else.

| Item | Value |
|---|---|
| Reflected polynomial | `0xEDB88320` (`crc32.c:36`) |
| Per byte | `crc = ((crc >> 8) & 0x00FFFFFF) ^ table[(crc ^ c) & 0xFF]` |
| Final | `crc ^ 0xFFFFFFFF` |
| Coverage | `sizeof(traceinfo_t) + tracelog_size` (`trace.c:44`) |

Control value, taken from the vendor implementation and not from our
own function: `"123456789"` gives **`0x10727FA2`**, where `zlib.crc32`
gives `0xCBF43926`.

A one-digit truncation of the polynomial, `0xEDB8832`, is a different
polynomial and yields a different sum. It survived a long time because
the check computed the expected value with the same function that
produced the actual one; a self-consistent error passes its own test.
It was caught by running the vendor reference program and comparing its
checksum against ours over the same 232-byte block: `0xF6D0F4D9` for the
truncated polynomial against `0xE816A333` for the correct one.

**Verified: stand** — with the corrected polynomial the images that had
been hanging started loading.

## 4. Event encoding

`Core/Src/trace.c:54-61` builds the event code as three bytes:

```c
eCode = (eCode << 8) + 0x01;    /* version marker, always 1 */
eCode = (eCode << 8) + value;
eCode = (eCode << 8) + id;
```

So `eventcode = (1 << 16) | (value << 8) | id`. The high byte is a
format version marker and is always `0x01`; a decoder should check it.
Timecodes and event codes for probe 03 appear on the stand's Event chart
in exactly the order written.

**Verified: stand.**

## 5. Timecodes

`trace.c:60` computes `timecode = DWT_CYCCNT / (HCLK / CLK_Prescaler)`
with `CLK_Prescaler = 1000000` (`trace.h:15`). At `HCLK = 25 MHz` the
divisor is therefore **25**.

**The service measures its time limit by real wall-clock time, not by
the timecode field.** A probe that waited 195 000 000 DWT cycles
reported 12.19 s by its own timecodes and was not killed.

The consequence matters for debugging: a wrong time divisor produces no
visible failure at all, it only mislabels the chart. A wrong checksum
produces a total loss of the result. **Verify the checksum first.**

**Verified: stand.**

## 6. Clock

| Item | Value | How |
|---|---|---|
| Source after load | HSE, `RCC_CFGR.SWS = 2` | probe 02 read the register on the stand |
| Crystal | 25 MHz | bounded from below, see below |
| AHB prescaler | `HPRE = 0`, no division | read from `RCC_CFGR` |
| `HCLK` | **25 MHz** | follows from the two rows above |

The crystal was not read from a datasheet and not derived from a
register. It was bounded: probe 13 waits exactly N DWT cycles with
SysTick off, and the service's own time limit is the only clock not
scaled by our own divisor. 150 000 000 cycles completed, and so did
195 000 000, giving a lower bound of about 24.4 MHz. Of the plausible
crystals — 8, 16, 25 MHz — only 25 MHz satisfies it. The vendor
reference agrees: it builds its PLL as `PLLM=25, PLLN=336, PLLP=2`,
i.e. 168 MHz from a 25 MHz crystal, and 16 MHz would give 107.5 MHz and
stretch every delay by three.

A corollary that cost real time: the frequency cannot be derived by
comparing a DWT count against an interval computed with our own
divisor. Both numbers scale with the divisor, so agreement between them
proves nothing.

**Anomaly, harmless.** `PLLCFGR` decodes to `PLLM=333`, `PLLN=1088`,
`PLLSRC=HSI`, which puts the VCO near 48 kHz, far outside spec. The PLL
is not selected, so it does not run. `SYST_CALIB` reads `1073760574`.
Neither is explained and neither affects the trace.

## 7. Limits

| Limit | Value | Verified |
|---|---|---|
| Image window | 76 KB at `0x2000D000` | QEMU |
| Image actually used | about 1.7 KB | QEMU |
| Trace capacity | **2557 records** (20460 bytes / 8) | QEMU; the stand's acceptance boundary is not checked |
| Loaded file size | exactly `__image_end - __image_start` | Stand |

Trace capacity was measured by requesting 3000 records: 2557 were
written and `tracelog_size` stopped at 24192 bytes. Past that point
writes land in the print region. Neither the vendor code nor our probe
checks the boundary, so the runtime has to know it.

**`._user_heap_stack` must be `NOLOAD`.** Without it,
`llvm-objcopy -O binary` appends 1536 zero bytes of heap and stack
reserve to the image, and the file the loader receives is longer than
the loaded content. The stand confirmed the file size then equals
`__image_end - __image_start` exactly.

## 8. Termination — the hard requirement

**The service does not show the trace of a program that did not finish.**
It waits for the completion signal and, absent one, reports:

```
Ошибка загрузки прошивки в ОЗУ SDK-1.1M #1, LoaderGeneric.waitInfo() Timeout
```

and shows nothing at all. The completion signal is the vendor's
`SDK_TRACE_Stop` (`trace.c:40-46`): compute the checksum over the header
and the trace, write it to `0x10000000`, then reset via
`SCB->AIRCR = 0x05FA0004`.

**The service does not distinguish the two ways of failing this.** A
checksum mismatch and a missing signal both produce the same silent
failure. From the interface alone you cannot tell "the sum is wrong"
from "the program never finished" — only from what was supposed to
happen.

**Verified: stand**, both ways. A probe identical to a working one
except that `SDK_TRACE_Stop` is not called produced exactly this error.

## 9. Telling a trap from a fault

Both arrive in `HardFault`. An escalated `BKPT` sets `HFSR.FORCED`
(`0x40000000`); an invalid access does not. That bit is the only way to
tell them apart.

`BKPT` is **not** itself fatal. A probe that traps, records the cause in
its handler, then computes the checksum and resets works on the stand.
A probe that traps, records the cause, and parks does not.

Note that the vendor reference has no `SDK_TRACE_PrintU32` at all — it
formats through `SDK_TRACE_Print(char *, ...)` with variadic arguments
(`trace.h:67`). A runtime without libc has to provide number formatting
itself, and ours is where the buffer bug described in
`experiments/clab-probe/HYPOTHESES.md` (H13) lived.

## 10. What QEMU can and cannot check

Machine `netduinoplus2`.

| Region | Status |
|---|---|
| Flash `0x08000000` | modelled |
| CCM `0x10000000`, 64 KB | **writes work** |
| SRAM `0x20000000`, 128 KB | modelled |
| SysTick, NVIC | modelled |
| GPIO `0x40020C00` | present, does not work — `IDR` always reads 0 |
| **DWT `0xE0001000`** | **absent**, `CYCCNT` always 0 |
| **RCC** | **not modelled**, `RCC_CFGR` and `PLLCFGR` read 0 |

QEMU is usable as the main loop for verifying the trace: everything in
sections 1-4 and 7-8 can be checked offline. Time cannot be, which is
why section 5 and section 6 needed the stand.

Loading a raw `.bin` with `-kernel` fails — QEMU places it at `0x0` and
dies with `Lockup: can't escalate 3 to HardFault`. The working recipe is
two loaders:

```sh
-device loader,file=X.bin,addr=0x00000000,force-raw=on
-device loader,file=X.bin,addr=0x2000D000,force-raw=on
```

The first triggers the normal reset path, the second places the image
where it will run. QEMU must start **without `-S`**: with it, `continue`
returns immediately instead of waiting for the park point.

## 11. Known unverified

Stated plainly, because these would otherwise read as measured.

- **Path A was not uploaded.** A program that traps and parks is inferred
  to fail for the same reason path C does (section 8), which was
  measured. The inference is sound but it is an inference.
- **The image size acceptance boundary is unknown.** Only that 76 KB is
  enough and about 1.7 KB was used.
- **The real time limit is unknown.** It is around 8 s and is enforced
  by the service, but its exact value was never bracketed. Probe 04 runs
  for about six seconds and completes.
- **Why the clang-built vendor reference hangs on the stand is not
  localised.** It completes in QEMU, where the clock tree is not
  modelled, and fails on the stand. One upload with markers between
  `HAL_Init`, `SystemClock_Config` and `main` would localise it. It was
  not pursued because the runtime does not use HAL, and `clang` + newlib
  + `ld.lld` on this board is itself a reason not to.