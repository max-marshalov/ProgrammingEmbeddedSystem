# Context

## Task

Prune skills with no matching intent in this repo, per R-SKILLS-4
(`specs/2026-10-07-prune-skills.md`). Approved plan: remove vendor
`hyperresearch` (submodule included), `graphviz-tools`, `context-management`.

## Starting state

- 38 surfaces: 19 authored + 19 vendored `hyperresearch` steps.
- Preloaded frontmatter metadata: 17847 chars (~4461 tokens) across all surfaces.
  The `hyperresearch` family alone = 8884 chars = **49% of the routing budget**.
- Zero compiler source exists (no `.kt`, `.g4`, `.c`). All four prior sessions and
  all three prior specs concern bundle maintenance, not the compiler.
- `knowledge-base/`, `tasks/`, `TASKS.md`, `.agents/context/` never created.
  `adrs/` also never created.

## Why these were removable

`docs/requirements.md` describes a compiler for an embedded language: Kotlin +
ANTLR4 (R19), LLVM IR -> `llc` -> `.bin` (R20), `flash`/`clab`/`qemu` profiles
(R21), DWARF + gdb (R22). Nothing in the requirements produces a diagram
(`graphviz-tools`) or maintains a cross-session topic store
(`context-management`).

Two independent findings for `hyperresearch`:
- 49% of preloaded metadata for a pipeline used only by explicit request.
- 9 of 19 surfaces ship literal `<< p.x >>` placeholders — upstream templates
  awaiting `hyperresearch install`. The agent reads placeholders, not procedure.

## Corrections made during analysis

- **`knowledge-graph` was initially judged droppable, then corrected.** It is
  load-bearing infrastructure, not a routable intent: `skill-forge.py register`
  rebuilds it and exposes `--no-graph`; `graph_extract.py` parses the ROUTER
  table and the VENDOR manifest; `AUTHORING.md:41` requires editing it to add a
  hub edge; `spec-workflow:57` uses it as a drift check; `evals/` uses
  `graph_query.py route` as its executable routing proxy. **Demoted, not
  deleted** — the router row goes, the scripts stay.
- **`adr-audit` was removed from the removal set on the user's instruction.**
  Rationale recorded in the spec Constraints so a later pass does not re-open it
  on the same "adrs/ never created" evidence: it captures the decisions this
  project is about to make (R18, R20, R21, R22).

## Projected effect

38 -> 17 surfaces; 17847 -> 8093 chars (~4461 -> ~2023 tokens), a 45% cut.

## Line-number citations verified against source

ROUTER 42/46-52/65/67/97/98/106, TREE 34-35/45/47, VENDOR 68-92,
deep-research 59/65-67/69, routing-smoke 73/115-117, agent-memory 40/50/71,
AGENTS 87-115, README 18-19/25-26/76/163-165/203-209. Two were wrong on first
draft (TREE 48 -> 45; README 19-20/27-30 -> 18-19/25-26) and were corrected.

## Spec

`specs/2026-10-07-prune-skills.md` (R-SKILLS-4), indexed in `specs/spec.md`
with a changelog entry, per the same-commit index rule.