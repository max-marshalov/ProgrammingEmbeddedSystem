# Specs

- [R-SKILLS: Repair project skill installation](2026-09-18-repair-skills.md)
- [R-SKILLS-2: Add researched project skills](2026-09-18-researched-skills.md)
- [R-SKILLS-3: Drop UI/UX skills](2026-10-05-drop-ui-skills.md)
- [R-SKILLS-4: Prune skills with no intent in this repo](2026-10-07-prune-skills.md)
- [R-RUNTIME-1: Fix the ITMO CLAB contract and land the runtime prototype](2026-10-12-clab-contract.md)
- [R-RUNTIME-2: Verify the standalone `flash` profile on SDK-1.1M (F427)](2026-10-29-standalone-f427.md)

## Changelog
- 2026-09-18: created R-SKILLS.
- 2026-09-18: created R-SKILLS-2 for prompt archival, Kotlin, compiler, and Graphviz skills.
- 2026-09-18: extended R-SKILLS-2 with researched ANTLR4 compiler guidance.
- 2026-10-05: created R-SKILLS-3 to remove the UI/UX skills (no UI in the requirements).
- 2026-10-07: created R-SKILLS-4 to drop vendor `hyperresearch`, `graphviz-tools`, and `context-management`; retain `adr-audit` and demote `knowledge-graph` to infrastructure.
- 2026-10-12: created R-RUNTIME-1 to land `experiments/clab-probe`, the verified ITMO CLAB contract, and ADRs 0001-0003. Introduces `experiments/` as a generated-layer folder and declares `adrs/`, `knowledge-base/`, `tasks/` and `TASKS.md` for the first time.
- 2026-10-16: dropped pointwise requirement-clause references from specs; the language specification is not yet stable, so a clause number is a moving target.
- 2026-10-29: created R-RUNTIME-2 for the real SDK-1.1M F427: identity, memory, HSI/PLL A/B, flash boot, UART6, CCM trace, DWARF, faults and EXTI. Added ADR-0004..0006 and the `sdk11m-f427-stand` knowledge card. Closed the no-debugger BKPT path (`HFSR.DEBUGEVT`, not `FORCED`) and the physical PC15 button/debounce checks.