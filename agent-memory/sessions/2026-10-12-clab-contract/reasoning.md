# Reasoning

Tradeoffs, rejected options, and the parts worth remembering after the
context is gone.

## The lesson that outlasts the findings

**A self-consistent error passes any self-check.**

All three defects found here shared this shape. The polynomial was
verified against a value its own function had produced. The number
formatter produced correct digits and corrupted only what came after.
The clock assumption was scaled together with every constant derived
from it, so the runtime was internally perfect and externally wrong.

Each one is invisible to any test that asks "is this consistent with
what we believe?" Each one is caught immediately by anything that asks
"is this consistent with something we did not produce?"

So the practical rule: **prefer a check whose expected value comes from
outside the system under test.** Running the vendor reference program
and comparing its checksum over the same byte block found the
polynomial. Reading the stand's Terminal found the formatter — the
checksum had passed, because `print` frames are not covered by it. The
service's own time limit found the clock, because it was the only clock
not scaled by our own divisor.

Corollary: when a check fails, ask whether the expected value and the
actual value came from the same code. If yes, the check is worthless and
the defect is somewhere upstream of both.

## Why the vendor reference was never made to work

The reference built with `arm-none-eabi-gcc` works on the stand. The
same reference built with `clang` + `ld.lld` + newlib does not. The
original hypothesis was "the loader rejects our toolchain"; that was
wrong and finding out why mattered more than the original question.

The same error came from our own probe differing only in not calling
`SDK_TRACE_Stop`. That settled it: the loader accepts the format and
fails at waiting for completion. The toolchain was never the problem.

What remains unlocalised is where the clang-built reference stops. It
completes in QEMU, and QEMU does not model the RCC block at all, so the
clock-tree setup that it presumably fails on never runs there. One
upload with markers between `HAL_Init`, `SystemClock_Config` and `main`
would localise it.

Not pursued. The runtime does not use HAL, so localising it buys nothing
for the actual deliverable — but the result is still load-bearing, as a
reason: it means `printf` and libc are the first thing that breaks if
anyone ever reaches for them, and debugging that later costs a fresh
experiment.

## Why the runtime owns termination

The obvious structure — deliver the trace when the program returns
normally — loses every error report, because the service's timeout
becomes the error channel and carries no information about the program.
The only reliable way to report an error in this environment is to
report it *in the trace* and then finish properly.

This also unifies the paths. One handler serves normal return, `@trap`
and invalid access; `HFSR.FORCED` is what tells the last two apart. One
place computes the checksum means one place for it to be wrong, and
`experiments/clab-probe` demonstrates what that costs when it is.

The uncomfortable part, recorded so it is not rediscovered: the service
reports a wrong checksum and a missing signal identically. There is no
diagnostic difference to exploit. Debugging starts from knowing what was
supposed to happen, not from the error text.

## Why no watchdog

The service enforces the time limit. A watchdog would add a failure mode
and cost cycles to duplicate it. And it would not help where it looks
useful: a hang the fault handler never sees produces a trace that
carries no information either way.

## What QEMU could and could not settle

Worth recording because it shaped the whole method. QEMU models CCM,
writes into it, and models SysTick and NVIC — enough to verify the entire
trace format, the event encoding and the termination behaviour for free.
It does not model DWT, GPIO or RCC. So it settled sections 1-4 and 7-8
of the facts, and time and clock had to be spent as uploads.

Two QEMU traps cost time and are now documented in the probe's README:
`-kernel` with a raw `.bin` does not work (QEMU places it at 0 and dies
with `Lockup: can't escalate 3 to HardFault`; use two `-device loader`
instead), and QEMU must start without `-S` or `continue` returns
immediately rather than waiting for the park point.

The third trap was a false negative of our own making: probe 03 reported
"SysTick not running" because `TICKINT` was never set and the
measurement window was too short for the free-running period to elapse.
The lesson generalises — **a measurement too short to distinguish the
hypotheses is not a measurement.**

## Format of the dump buffers

`tracelog_size` and `printlog_size` are in bytes, and each trace record
is 8 bytes. The vendor code divides by 8 to index and adds 8 to the
size, so both halves are consistent and both are easy to get wrong by
factor eight. Worth stating because nothing in the structure hints at
it.

## Future notes

- The trace capacity of 2557 records is a property of the fixed buffer
  map, not a tunable. Past it, writes land in the print region, and
  neither the vendor code nor the prototype checks. The runtime must
  know the number.
- `._user_heap_stack` must stay `NOLOAD` in every profile. Without it
  the image carries 1536 zero bytes that the loader receives.
- DWARF line tables are verified locally by `make check`. What is not
  verified is a real `break file:line` on the stand for an image built
  by this pipeline — tracked as a task, not as a known-good.