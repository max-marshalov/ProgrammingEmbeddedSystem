# ADR-0001: Build the runtime without HAL and libc

**Status**: Accepted
**Date**: 2026-10-12

## Context

The runtime has to be built with the same pipeline as the compiler
output: `clang` to LLVM IR, `ld.lld` to ELF, `llvm-objcopy` to `.bin`.
The only third-party source available for the target is
`docs/vendor/SDK_cLAB`, a CubeMX project targeting the STM32F4
Discovery: STM32 HAL, newlib, a CubeMX-generated startup script and
scatter file, and a Makefile that drives `arm-none-eabi-gcc`.

Two constraints pull in opposite directions. The backend is pinned to
LLVM tooling, which means `ld.lld` and `clang`. The HAL project assumes
`arm-none-eabi-gcc` and the ARM vendor startup assembly. Something has
to give, and the choice decides whether the runtime is a port of
existing code or a from-scratch layer.

The question was settled by measurement rather than preference: a
reference program from the vendor SDK, rebuilt with `clang` + `ld.lld` +
newlib, runs to completion in QEMU with a byte-exact checksum, and
fails on the physical stand with the loader timeout.

## Considered Options

* **Port the STM32 HAL, rebuild it with the LLVM toolchain** — keep the vendor driver layer, change only how it is compiled and linked.
* **Write the runtime from scratch, freestanding, with no HAL and no libc** — direct register access, own startup, own formatting and memory primitives.
* **Link the vendor HAL against newlib, keeping GCC for that part only** — a hybrid: LLVM for program code, `arm-none-eabi-gcc` for the driver layer.

## Decision

We use a freestanding runtime written from scratch, with no STM32 HAL,
no libc and no CubeIDE-generated code.

The runtime touches registers directly, carries its own reset handler
and vector table, and implements the handful of library primitives it
needs — number formatting, delay, string copy — in its own source. The
pipeline is exactly the one the compiler output will use, so the link
script, the ABI flags and the objcopy step get exercised before the
compiler exists rather than at integration time.

## Consequences

**Positive:**

* The runtime is provably buildable with the compiler's own pipeline; no
  step of it is untested until integration.
* The vendor SDK stays a read-only reference. Nothing in it needs
  porting, forking or patching, so the GPL-3.0 submodule stays clean.
* Binary size stays far inside the profile budget: about 1.7 KB against
  a 76 KB window for the `clab` profile.
* The program is a few dozen source files, all readable in one sitting.

**Negative:**

* Every primitive the language exposes has to be written and tested
  here. Nothing is inherited from HAL.
* A newlib escape hatch is closed. The measured failure of the vendor
  reference under `clang` + newlib means that if `printf` or another
  libc function is ever wanted, the failure has to be debugged again
  from scratch before it can be used.
* Peripheral support is limited to what the language actually needs.
  Anything broader would have to be written here too.

**Neutral:**

* The `clab` and `qemu` profiles share the same trace, checksum and
  startup sources; only the link script origin differs.
* Comments are written in Russian throughout, as the project requires.

## Alternatives Rejected

### Port the STM32 HAL, rebuild it with the LLVM toolchain

The vendor HAL rebuilt with `clang` + `ld.lld` + newlib does not reach
the end of its own program on the physical stand: the loader reports
`waitInfo() Timeout`, the same symptom as a program that never signals
completion. It does complete in QEMU, which does not model the RCC
register block, so the clock-tree path is not exercised there. The
failing stage has not been localised, so the cause is not known.
Porting would bring in a driver layer whose behaviour on the stand is
not established. A from-scratch layer contains only register accesses it
was written to make, and its behaviour on the stand is checked directly.

### Link the vendor HAL against newlib, keeping GCC for that part only

This makes the build a two-compiler hybrid, so the object the runtime
links against is not built by the toolchain under test. It also makes
the final `.bin` depend on GCC's linker script conventions and start-up
ordering, which is exactly the part that would then differ between the
hand-written runtime and the compiler's output. The saving is one
driver layer; the cost is that the pipeline is no longer the pipeline.

## Related

* Supersedes: —
* Superseded by: —
* Related ADRs: ADR-0002 (the clock tree comes from the loader, so the
  runtime configures no PLL — a consequence of owning startup code),
  ADR-0003 (the runtime owns termination, including from its own fault
  handlers)