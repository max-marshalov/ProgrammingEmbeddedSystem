# Notes — strip unstable spec anchors

- **Date:** 2026-10-16
- **Type:** tiny maintenance edit (comments, help text, docs prose)

## Task

Remove pointwise references to requirement clauses (R1–R22, N1, N2) and to
language-specification sections (§6.1, §6.2, §10.3, §10.4) from the repository,
priority `experiments/`. Rationale: the language specification is not yet
stabilized, so a clause number is a moving target and must not be cited
pointwise.

## Decisions

- Removed **both** requirement IDs and spec §-numbers; kept whole-file
  references (`docs/language_spec.md`, `docs/stdlib_spec.md`) — a file is not
  a clause.
- Replaced each anchor by a self-contained statement, so the comment reads
  without a lookup: e.g. `требование §6.2 спецификации языка` → the handler
  rule itself; `требование N1` → `бюджет профиля`; `а R19–R21` → `а конвейер
  сборки`.
- Scope: `experiments/clab-probe/` (18 anchors, 8 files) + live `adrs/0001`,
  `adrs/0003`, `tasks/T-2.md`, `tasks/T-3.md`. Left untouched, by decision:
  historical `specs/2026-10-05`, `2026-10-07`, `2026-10-12` and
  `agent-memory/sessions/*` (they record what was cited at the time), and
  `docs/` (human-only source, defines the numbers).
- `experiments/clab-probe/HYPOTHESES.md` left as is: it says "требование"
  without a number.

## Outcome

- `rg '§[0-9]|\bR[0-9]{1,2}\b|\bN[12]\b' experiments/ adrs/ tasks/` → empty.
- `make all-probes` builds; `build/01_smoke/probe.bin` byte-identical
  (`cab644b9c45cf98679b81610cb81da70aa9c2d01b013999448ab935dd4310c7b`).
- `make help` renders the updated labels.
- `git status --short docs/` → clean; no file under `docs/` changed.
- No behavioral change: comments and `echo` strings only.

Related: R-RUNTIME-1, `[[2026-10-12-clab-contract]]`.
