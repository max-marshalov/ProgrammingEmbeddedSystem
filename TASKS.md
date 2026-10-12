# Task registry

<!-- Local tasks. Status: backlog | todo | in-progress | done | dropped -->
| ID | Title | Status | Links |
|---|---|---|---|
| T-1 | Terminate the trace from the fault handler | todo | [tasks/T-1.md](tasks/T-1.md), [ADR-0003](adrs/0003-terminate-the-trace-on-every-path.md), R-RUNTIME-1 |
| T-2 | Confirm DWARF debugging on the stand | todo | [tasks/T-2.md](tasks/T-2.md), R-RUNTIME-1 |
| T-3 | Promote the prototype runtime core | todo | [tasks/T-3.md](tasks/T-3.md), R-RUNTIME-1 |
| T-4 | Close the open items in the contract record | todo | [tasks/T-4.md](tasks/T-4.md), R-RUNTIME-1 |

## Ordering

T-1 is the only one that blocks anything: without termination from the
fault handler the runtime cannot report an error at all, and the service
reports the failure as a load error.

T-2 is independent of the other three and needs stand time, so it can
run in parallel with whatever the compiler work is doing.

T-3 waits for the compiler to produce its first image. Until then the
runtime has no caller and the split is guesswork.

T-4 has the lowest urgency: all four open items have working estimates
today, and each costs a stand upload. Take the ones whose estimate
stops being good enough.

## Changelog

- 2026-10-12: created T-1 to T-4 with R-RUNTIME-1, after the contract of
  the loading service was established and the runtime decisions recorded.