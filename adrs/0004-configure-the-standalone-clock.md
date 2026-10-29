# ADR-0004: Configure the clock in the standalone profile, inherit it in cLab

**Status**: Accepted
**Date**: 2026-10-29
**Supersedes**: ADR-0002 for the `flash` profile only; ADR-0002 still applies to `clab`

## Context

The runtime must know `HCLK` before it can time anything: trace
timecodes, `delay_ms`, SysTick reloads and the USART6 baud divisor.

Two environments behave differently. In cLab the loading service has
already started the 25 MHz HSE and left the board on it; ADR-0002
measured that and chose to inherit it. On a standalone SDK-1.1M there is
no loader: after reset the F427 runs from HSI at 16 MHz, the PLL is off,
and `RCC_CFGR=0`. The old cLab constant `BOARD_HCLK_HZ=25000000` is
therefore wrong by 25/16 = 1.5625 on the real board.

The experiment `experiments/sdk11m-probe` measured both options on the
same image:

* A — stay on HSI 16 MHz, no PLL, `FLASH_ACR=0`.
* B — HSE 25 MHz, PLL M=25/N=336/P=2/Q=4, 168 MHz, `FLASH_ACR=0x705`
  (5 wait states), APB1 /4 = 42 MHz, APB2 /2 = 84 MHz.

A 1,000,000-iteration workload took 16,000,018 cycles at A and
16,000,066 at B — the same code, so the cycle count is the same, but
wall time fell from 1.000 s to 0.095 s (≈10.5×). `delay_ms(1000)`
measured 168,063,192 cycles against 168,000,000 expected (+0.038%) at B
and 16,065,149 against 16,000,000 (+0.41%) at A. Three repeated B runs
were identical. UART6 at 115200 passed 512/512 bytes at both clocks.
The PLL path fell back to HSI and set `g_clock_fallback=1` when HSE did
not become ready.

## Considered Options

* **Keep HSI 16 MHz on standalone** — simplest, no PLL failure mode, but
  leaves ~10× performance unused and keeps the cLab constant wrong.
* **Configure HSE 25 → PLL 168 MHz** — matches the vendor clock tree and
  the cLab frequency; adds a timeout and a fallback path.
* **Configure 180 MHz with overdrive** — the F427 maximum; not measured,
  more complex, and unnecessary for the first runtime.
* **Hard-code 168 MHz after configuring the PLL** — works until the
  fallback fires, then every time constant is wrong by 10.5×.

## Decision

For the standalone `flash` profile, the runtime starts HSE, configures
the PLL to 168 MHz, sets 5 flash wait states and the APB prescalers, and
switches `SW` to PLL. If HSE does not become ready within the timeout,
it stays on HSI, sets `g_clock_fallback=1`, and keeps every derived
constant at 16 MHz.

Regardless of which path succeeded, `clock_hz()`, `clock_apb1_hz()` and
`clock_apb2_hz()` derive the frequencies from the RCC registers rather
than from a compile-time constant. `delay_ms` and the USART6 BRR use
those functions.

The `clab` profile keeps ADR-0002's behaviour: it does not touch the
clock tree and inherits the loader's 25 MHz HSE.

168 MHz is chosen over 180 MHz: it is the vendor configuration, needs no
overdrive sequence, and already gives the measured 10.5×.

## Consequences

**Positive:**

* The standalone board runs at a known, measured 168 MHz, and the same
  code is ~10.5× faster than at reset.
* A PLL failure degrades to a correct 16 MHz rather than to wrong timing.
* `delay_ms` is accurate to 0.04% over a second, which is enough for the
  language's timing use cases.
* The cLab contract and its 25 MHz constant remain untouched.

**Negative:**

* The flash profile now owns a PLL bring-up path with a timeout, flash
  wait states and APB prescalers — code that can hang before the first
  trace record if it is wrong.
* The runtime carries two clock policies, one per profile, and must keep
  them from leaking into each other.
* 168 MHz is not the F427 maximum; 180 MHz remains unmeasured.

**Neutral:**

* HSI fallback is observable as `g_clock_fallback` and in the UART boot
  line, so a silent fallback is not completely silent.

## Alternatives Rejected

### Keep HSI 16 MHz

It is the safest bring-up state and was useful as the A arm, but it
leaves the board at 6% of the measured throughput and preserves a
constant that is only correct in cLab. Rejected as the target; retained
as the fallback.

### Configure 180 MHz with overdrive

The F427 supports it, but it needs the overdrive sequence and a voltage
scale change, neither of which was measured. The gain over 168 MHz is
7%, not worth an unverified power/clock path in the first standalone
runtime.

### Hard-code 168 MHz after PLL setup

This is the failure mode the experiment was designed to catch: if HSE
fails, the fallback runs at 16 MHz while every delay and baud divisor
still assumes 168. Deriving from RCC registers costs a few reads and
removes the class.

## Related

* Supersedes: ADR-0002 for the `flash` profile only.
* Superseded by: —
* Related ADRs: ADR-0005 (standalone console), ADR-0006 (F427 target).
* Evidence: `experiments/sdk11m-probe/HYPOTHESES.md` HW2-HW4;
  `specs/2026-10-29-standalone-f427.md`.
