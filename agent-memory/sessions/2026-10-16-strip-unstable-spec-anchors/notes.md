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
- Scope, phase 1: `experiments/clab-probe/` (18 anchors, 8 files) + live
  `adrs/0001`, `adrs/0003`, `tasks/T-2.md`, `tasks/T-3.md`.
- Scope, phase 2 (follow-up, same day): the three specs that carried anchors —
  `specs/2026-10-05-drop-ui-skills.md`, `specs/2026-10-07-prune-skills.md`,
  `specs/2026-10-12-clab-contract.md` — plus a `specs/spec.md` changelog line.
  Evidence that anchors rot: `2026-10-05` tagged Kotlin+ANTLR4 as `R13`, but
  `docs/requirements.md` now numbers R13 "встроенные функции".
- Left untouched, by decision: `agent-memory/sessions/*` historical records and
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

## Phase 2 outcome (specs/)

- `rg '§[0-9]|\bR[0-9]{1,2}\b|\bN[12]\b' specs/` → empty.
- `specs/spec.md` carries the 2026-10-16 changelog entry in the same change.
- `agent-memory/sessions/*` keep their R-ids by decision (historical record).
- Still no behavior change.

## Phase 3 — contract (citation rule)

- The human author added an inline "не стабилизирована" banner to
  `docs/language_spec.md`, `docs/stdlib_spec.md` and `docs/requirements.md`.
  The agent did not touch `docs/` (human-only territory).
- Agent contract updated to match: `AGENTS.md`, `README.md` and
  `agents-workflow/AGENTS.md` now say cite `docs/` **by file**; a section or
  clause number is cited only for a document marked stable, and the three
  unstable docs are cited as a whole.
- Rationale: the contract previously *instructed* pointwise citation
  ("file + page/section"), so a banner in `docs/` alone would contradict it.

Related: R-RUNTIME-1, `[[2026-10-12-clab-contract]]`.
