# Spec analysis

## Requirement

Extend the runtime evidence from cLab (R-RUNTIME-1) to the standalone
`flash` profile on the real SDK-1.1M F427, and record the results in the
repository's generated layer.

## Chosen scope

**One experiment, seven probes.** The board is the scarce resource; one
image answers several questions. The probes share startup, clock, UART,
trace and fault code, and each adds one question.

**Both clock arms, then one decision.** A/B is not a permanent runtime
switch: it is a measurement that ends in ADR-0004. The losing arm stays
only as the HSE-failure fallback.

**Both console transports.** UART for live output and debugger-free
faults; CCM for structured post-mortem. The cLab trace format is not
reused verbatim because there is no service to read it; the event idea
is reused, the header is local.

**F427 and F407 both remain.** F427 is the primary standalone target;
F407 is the cLab/reference target. Two linker scripts and two IRQ lists
are cheaper to audit than an `#ifdef` superset.

## Non-goals

- Editing `docs/`. The Type 407/427 mismatch, the undefined `print`
  signature and the R16 "register" wording are reported, not patched.
- Compiler or `.luch` frontend work. Only the runtime is measured.
- 180 MHz, overdrive, second-bank code placement, RDP decoding.
- A full F407 standalone port.
- Turning the probe into the runtime. T-5 does the promotion; this
  experiment keeps its own build.

## Acceptance criteria

- Identity and memory map match the F427 datasheet and are read back.
- A and B both boot; B is stable, faster and within 1% delay error.
- A flash image boots from `0x08000000` without a loader.
- UART6 passes a 512-byte pattern at both clocks.
- DWARF breakpoint, step and variable work.
- Trap and invalid-address paths are distinguishable; unaligned access
  raises UsageFault.
- EXTI15 reaches IRQ40.
- Facts, decisions and tasks are landed; `docs/` is untouched.

## Result against the criteria

All criteria are met. T-9 closed the no-debugger trap path: BKPT
escalates with `HFSR.DEBUGEVT=0x80000000`, not `FORCED`, while the code
stays in `luch_error_code`/`R0`; a genuine BusFault remains code 0.
T-10 closed the button: PC15 is active low, four presses gave eight
clean EXTI edges, and the board's RC network removes bounce. The
"invalid address" criterion produced a negative result: arbitrary
unmapped reads do not fault, so R17 needs a range check or MPU. That
negative is recorded in the KB card and the spec rather than smoothed
over.

## Open questions

- Can the cLab `HFSR.FORCED` claim be reproduced with the service, or
  was it an artifact of that loader path? The runtime does not depend
  on it.
- Is 180 MHz worth the overdrive sequence?
- Can the second flash bank hold code, not just a pattern?
- What is the actual RDP level?
- What `print` signature will the language adopt?
