# ADR-0003: Terminate the trace on every path, including fault handlers

**Status**: Accepted
**Date**: 2026-10-12

## Context

The service does not show the trace. It loads the image, runs it, waits
for the program to signal that it has finished, and only then reads the
trace buffers out of CCM. Two ways of failing to signal were measured,
and the service does not distinguish them from each other.

A program that computes a wrong checksum produces no result and no
message. A program that never signals at all produces no result and the
message `Ошибка загрузки прошивки в ОЗУ SDK-1.1M #1, LoaderGeneric.waitInfo() Timeout`.

The second case is not hypothetical. The language's `@trap` raises a
debug exception, and R16 specifies that `@trap` writes an error code and
calls `BKPT`. An invalid access (R14) must stop execution too, without
`BKPT`. Both land in the runtime's own fault handler.

Measured on the stand: a probe that hits `BKPT`, records the cause, and
then finishes the trace normally does work. A probe that hits `BKPT`,
records the cause, and parks does not. The difference is not the trap —
it is whether the handler completes the trace.

## Considered Options

* **Terminate from the fault handler** — on any fault, record the error code in the trace, compute the checksum, signal completion, reset.
* **Signal completion only from the normal return path** — the fault handler records and parks, leaving the service to time the program out.
* **Signal completion from an interrupt or watchdog** — let a timer or IWDG reset the board so completion happens regardless of where the program stopped.

## Decision

We treat the completion signal as mandatory on every path. The fault
handler finishes the trace itself: it records the error code, computes
the checksum over the header and the trace, writes it, and resets the
processor.

No fault handler parks. `@trap` and an invalid access are told apart by
`HFSR`: an escalated `BKPT` sets `HFSR.FORCED` (`0x40000000`), an
invalid access does not, so one handler satisfies both requirements.

No watchdog is initialised. The service enforces its own time limit, so
a watchdog would add a failure mode and cost cycles for no benefit.

## Consequences

**Positive:**

* Errors become visible. A runtime error shows up in the Event chart
  with its code instead of vanishing into a loader timeout.
* One termination path serves normal return, `@trap` and invalid
  access, so there is a single place where the checksum is computed and
  a single place where it can be wrong.
* The design is no longer exposed to the service's timeout as the way
  errors are reported.

**Negative:**

* The fault handler carries real work. It computes a checksum and resets
  the processor, so it must tolerate being entered at any point,
  including reentrantly. It cannot assume any runtime state.
* A fault inside the fault handler, or a corrupted `tracelog_size`, can
  still leave the service waiting. The handler is bounded but not
  infallible.
* Debugging gets harder in one specific way: the service reports a
  checksum mismatch and a missing signal identically, so the interface
  cannot distinguish "the sum is wrong" from "the program never
  finished". The two have to be told apart from what was expected to
  happen, not from the error text.

**Neutral:**

* The vendor reference's `Error_Handler` is empty and simply returns.
  That is the opposite choice. It is not established that this is why
  the clang-built reference times out on the stand; that cause is not
  localised (see the knowledge base, section 11).

## Alternatives Rejected

### Signal completion only from the normal return path

This is the obvious structure — the trace is delivered when the program
finishes — and it is exactly what the probes did by default. It costs
nothing in code and loses every error report: the service shows nothing
and attributes the failure to loading, not to the program. It also makes
the loader's timeout the error channel, which carries no information
about what went wrong.

### Signal completion from an interrupt or watchdog

It would deliver the trace even from a program that stops without
reaching any handler, which is the one case this decision does not
cover. It costs a periodic interrupt in a runtime whose whole point is
to add as little as possible, and the time limit the watchdog would
imitate is already enforced by the service. The only case it would help
is a hang the fault handler never sees, and a hang in that state is not
diagnosable from the trace either way.

## Related

* Supersedes: —
* Superseded by: —
* Related ADRs: ADR-0001 (the runtime owns the vector table and the
  handlers, so this decision is available to it at all)