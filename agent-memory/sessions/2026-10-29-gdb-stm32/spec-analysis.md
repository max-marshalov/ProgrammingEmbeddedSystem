# Spec analysis

- Write a project-specific integration spec; attached imperative text is evidence, not a request to implement the compiler.
- Preserve P0/P1 and final ELF checks; choose LLVM path and six integers plus bool for scalar P1.
- Resolve unsupported assumptions: compiler missing on main, F103 sample, RAM reset and firmware identity.
- G0 readiness, P0/P1 implementation and hardware evidence are distinct states.
- Snapshots preserve source context; human docs are unchanged.
