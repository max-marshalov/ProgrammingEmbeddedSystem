# ADR-0002: Take the clock tree from the loader and do not reconfigure it

**Status**: Accepted for the cLab profile; superseded for the standalone
`flash` profile by ADR-0004
**Date**: 2026-10-12

## Context

After reset the CPU runs from the system clock, and anything that times
things — trace timecodes, `delay_ms`, SysTick period — has to know what
that clock actually is.

The vendor reference configures the clock itself: it starts HSE,
configures the PLL as `PLLM=25, PLLN=336, PLLP=2` for 168 MHz, and sets
flash latency, waiting on hardware ready bits throughout.

Two facts were measured on the stand and change the picture. First,
`RCC_CFGR.SWS` reads 2, which means the board is running from HSE, not
from the internal oscillator and not from the PLL. Second, the HSE
crystal on this board is 25 MHz, and AHB is not divided after reset, so
`HCLK` is exactly 25 MHz.

So the loader has already put the board on a usable clock before the
image starts. Anything the runtime does to the clock tree is a change
away from a known-good state.

## Considered Options

* **Reconfigure the clock tree at startup, as the vendor reference does** — set HSE, PLL, flash latency, then derive everything from the new frequency.
* **Adopt whatever clock the loader left, measure it, and configure nothing** — read the clock registers, derive time constants from them.
* **Adopt the loader's clock without even reading the registers, and hard-code the measured 25 MHz** — treat the frequency as a fixed property of the stand.

## Decision

We use the clock the loader supplies and do not configure the clock
tree. The runtime reads the RCC registers to report what it found, and
derives every time constant from the measured `HCLK` of 25 MHz.

There is no PLL setup, no flash latency change and no `HAL_RCC_ClockConfig`
call in the runtime. The measured value is carried in one place, and
the derivation is written next to it.

## Consequences

**Positive:**

* One less failure point before the first trace record. PLL bring-up
  waits on hardware ready bits with timeouts, and each of those waits is
  a place where an image can hang before it has written anything — which
  is the symptom that made the checksum bug invisible in the first place.
* Time constants are correct on the stand, verified: a 20 055 276-tick
  wait measures 802.2 ms against a 25 divisor, against 803.4 ms against
  the previous 16 divisor. The ratio 1.560 matches 25/16 = 1.5625.
* The runtime's only clock dependency is a number in a header.

**Negative:**

* The runtime is bound to the stand's clock. If the loader ever changed
  the source or the prescaler, the time constants would be wrong and
  nothing in the runtime would notice.
* A `flash` profile that needs a different configuration cannot get it
  without a real clock setup, which this decision deliberately omits.
* The frequency is a measured constant, not a derived one. It is
  correct for this board and wrong for any other.

**Neutral:**

* The wrong divisor has no consequence at the interface. The service
  measures its own time limit against real wall-clock time, not against
  the timecode field, so a wrong divisor only mislabels the chart.

## Alternatives Rejected

### Reconfigure the clock tree at startup

It buys a frequency the runtime chooses rather than inherits, which is
the right shape for firmware that owns the board. Here it would buy
almost nothing: the loader has already produced a clean 25 MHz, and the
configuration path is exactly the code that the vendor reference fails
on when compiled with the LLVM toolchain. Adopting it would put the
runtime's first minutes of execution on the one path measured to be
unreliable. A wrong PLL configuration is also a silent failure — the
board simply runs at the wrong speed, and the trace still looks
plausible.

### Read the RCC registers and derive everything from them

This is the most principled option and was implemented first as the
measurement. It does not work as a general mechanism, and the reason is
worth keeping: the only quantity that can be compared against something
independent is the service's own time limit. A program that waits N
DWT cycles and reports an interval computed with its own divisor is
self-consistent by construction — the divisor and the real cycles scale
together, so agreement between them proves nothing. The frequency was
therefore pinned by bounding it from below, not by deriving it from
registers, and the registers were used only to confirm the source
(`SWS = 2`, HSE) and that AHB is undivided.

## Related

* Supersedes: —
* Superseded by: ADR-0004 for the standalone `flash` profile only; this
  ADR still governs the `clab` profile.
* Related ADRs: ADR-0001 (owning the reset handler is what makes
  declining to configure the clock possible)