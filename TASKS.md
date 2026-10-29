# Task registry

<!-- Local tasks. Status: backlog | todo | in-progress | done | dropped -->
| ID | Title | Status | Links |
|---|---|---|---|
| T-1 | Terminate the trace from the fault handler | todo | [tasks/T-1.md](tasks/T-1.md), [ADR-0003](adrs/0003-terminate-the-trace-on-every-path.md), R-RUNTIME-1 |
| T-2 | Confirm DWARF debugging on the stand | done | [tasks/T-2.md](tasks/T-2.md), R-RUNTIME-1, R-RUNTIME-2 |
| T-3 | Promote the prototype runtime core | todo | [tasks/T-3.md](tasks/T-3.md), R-RUNTIME-1 |
| T-4 | Close the open items in the contract record | todo | [tasks/T-4.md](tasks/T-4.md), R-RUNTIME-1 |
| T-5 | Promote the F427 standalone `flash` profile | todo | [tasks/T-5.md](tasks/T-5.md), R-RUNTIME-2, ADR-0004, ADR-0006 |
| T-6 | Add the F427 IRQ enum, vector table and F407 split | todo | [tasks/T-6.md](tasks/T-6.md), R-RUNTIME-2, ADR-0006 |
| T-7 | Decide and implement the `print` ABI | backlog | [tasks/T-7.md](tasks/T-7.md), R-RUNTIME-2 |
| T-8 | Verify DWARF for compiler-emitted images | todo | [tasks/T-8.md](tasks/T-8.md), R-RUNTIME-2 |
| T-9 | Verify BKPT escalation without a debugger | todo | [tasks/T-9.md](tasks/T-9.md), R-RUNTIME-2 |
| T-10 | Verify the physical button and debounce | backlog | [tasks/T-10.md](tasks/T-10.md), R-RUNTIME-2 |

## Ordering

T-1 still blocks cLab error reporting: without termination from the
fault handler the service reports a load error instead of the program's
failure. The standalone side of the same path is verified in
R-RUNTIME-2, but cLab has its own termination condition.

T-2 is done for the clang reference pipeline; T-8 is its
compiler-emitted-image half and waits for the first compiler image.

T-3 waits for the compiler to produce its first image. T-5 can start
earlier: it promotes the already measured F427 boot path, and the
compiler plugs into it later. T-6 is independent of both and can run in
parallel.

T-4 has the lowest urgency: its items have working estimates today, and
each costs a stand upload. T-9 is a small bench check that closes the
fault-path evidence and needs a physical reset, not code. T-10 needs
manual bench access.

T-7 depends on a language-surface decision (`print`) and stays in the
backlog.

## Changelog

- 2026-10-12: created T-1 to T-4 with R-RUNTIME-1, after the contract of
  the loading service was established and the runtime decisions recorded.
- 2026-10-29: marked T-2 done for the clang pipeline; created T-5..T-10
  from R-RUNTIME-2 (F427 standalone profile, IRQ/linker, `print`, compiler
  DWARF, no-debugger trap, physical button).