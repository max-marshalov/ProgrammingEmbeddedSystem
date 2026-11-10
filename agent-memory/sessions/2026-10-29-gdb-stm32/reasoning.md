# Decisions and tradeoffs

- Selected LLVM metadata plus stable O0 slots; P0-only is the first stage, optimized SSA and runtime instrumentation deferred/rejected for initial full support.
- Source spans use UTF-8 bytes with explicit ANTLR conversion; DWARF column=0 initially.
- Scalar C-compatible debug profile is proposed with ABI/representation gate, not blanket C semantics.
- Same-build ELF/BIN and independent target readback identity; cLab GDB unconfirmed.
- User authorized discarding unrelated own changes and branching from main; no broad clean/reset performed.
