# Cortex-M volatile and critical-section test evidence

Date: 2026-11-10. Scope: compiler tests for 32-bit STM32F427/Cortex-M4;
the normative language contract remains `docs/language_spec.md`.

- LLVM's [Language Reference, volatile memory accesses](https://llvm.org/docs/LangRef.html#volatile-memory-accesses)
  requires preserving the number and relative order of volatile accesses. It
  explicitly does not give cross-thread synchronization and permits ordinary
  accesses to move relative to volatile ones. Test repeated discarded reads and
  writes under optimization separately from compiler memory barriers.
- ST's [PM0214 STM32 Cortex-M4 programming manual](https://www.st.com/resource/en/programming_manual/dm00046982-stm32-cortexm4-mcus-and-mpus-programming-manual-stmicroelectronics.pdf)
  describes DMB, DSB and ISB as distinct hardware barriers. For halfword/word
  accesses, it also documents that UNALIGN_TRP determines whether otherwise
  supported unaligned accesses trap. Therefore a test must verify the language's
  explicit dynamic-alignment trap rather than assume the reset setting traps.
- Local evidence `specs/2026-10-29-standalone-f427.md` records physical tests
  of a **C model** of nested PRIMASK save/restore; it does not establish that
  emitted Luch code is correct. QEMU tests likewise do not prove real peripheral
  behavior or physical interrupt timing.

Remaining uncertainty: the language does not yet provide ISR declarations or
IRQ save/restore. Testing interrupt-handler interference and transitive effects
of callees that might re-enable interrupts remains open in T-14. The language
specification does not define inline assembly, and excludes separate atomic
types/exclusive access; these are not silently inferred from ARM support.
