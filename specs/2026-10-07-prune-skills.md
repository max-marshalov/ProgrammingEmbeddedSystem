# R-SKILLS-4: Prune skills with no intent in this repo

## Problem

The bundle carries 38 surfaces: 19 authored plus 19 vendored `hyperresearch`
steps. Measured against the project this repo actually is — a Kotlin + ANTLR4
compiler (R19) emitting LLVM IR (R20) to `.bin` with DWARF (R22) across three
profiles `flash`/`clab`/`qemu` (R21) — most of that metadata is spent on intents
that do not exist here.

Three findings drive the change:

1. **Metadata cost.** Frontmatter descriptions are preloaded every turn. All 38
   descriptions total 17847 chars (~4461 tokens). The `hyperresearch` family
   alone accounts for 8884 chars — **49% of the routing budget** — for a
   pipeline used only by explicit request and never run.
2. **Unrendered templates.** 9 of the 19 vendored surfaces ship literal
   `<< p.x >>` placeholders (`hyperresearch-2-width-sweep` has 18,
   `-10-triple-draft` 9, `-4-loci-analysis` 7, `-1-5-chapter-partition` 5).
   They are upstream templates awaiting `hyperresearch install`; the agent reads
   placeholders, not a procedure. Both recorded runs under `research/runs/` were
   **light** tier, and both were about this skill bundle.
3. **Unbuilt generated layer.** `knowledge-base/`, `tasks/`, `TASKS.md` and
   `.agents/context/` have never been created. Every session in `agent-memory/`
   and every spec in `specs/` concerns bundle maintenance. No compiler source
   exists (no `.kt`, `.g4`, `.c`). The bundle was tuned for its own upkeep
   rather than for R13-R22.

Precedent: R-SKILLS-3 removed `ui-design` and `vendor/emilkowalski-skills` for
the same reason — preloaded metadata with no matching intent in this repo.

## Goals

- Cut preloaded frontmatter metadata from 17847 to at most 8093 chars, and from
  38 to at most 17 surfaces.
- Remove the vendor machinery entirely when no vendor remains: no submodule
  entry, no manifest row, no managed `.gitignore` block.
- Leave zero dangling references: every `ROUTER.md`, `TREE.md`, `AGENTS.md` and
  `README.md` target resolves to a present `SKILL.md`.
- Keep the bundle's routing validator (`knowledge-graph`) working, since it is
  the executable check that the first two goals actually hold.
- Reduce preloaded metadata without adding a single new dependency.

## Non-goals

- Adding `llvm-ir-backend`, `embedded-bare-metal` or `conformance-testing`.
  Those follow in R-SKILLS-5 once the cut is measured.
- Deciding `issue-workflow` and `prompt-archive`. Both stay for now;
  `issue-workflow` has no issues in use, and `prompt-archive` costs a script
  run plus two writes on every turn for an archive nothing reads back.
- Changing any `SKILL.md` body that is not listed for purge. This is a removal
  pass, not a rewrite pass.

## Approach

Remove, in this order:

1. **Vendor `hyperresearch`, including the submodule.** Run `vendor unlink`
   *before* deleting the submodule so the managed `.gitignore` block regenerates
   clean, then `git rm` the submodule and drop its `.gitmodules` entry.
2. **`graphviz-tools`** (465 chars, 116-line body, 4 scripts). No requirement
   produces a diagram; ROUTER already concedes it overlaps `knowledge-graph`.
3. **`context-management`** (118 lines). `.agents/context/` was never created,
   and its description has shadowed `agent-memory` since the 2026-09-18 gap
   report without resolution. `agent-memory` retains session state.

Purge every live reference so routing cannot select a removed skill:

- `agents-workflow/AGENTS.md` — vendor section (lines 87-115)
- `skills/ROUTER.md` — the `hyperresearch` row (42) and prose (46-52); the
  `context-management` (65) and `graphviz-tools` (67) intent rows; the
  `graphviz-tools` entry in the *Tool-Heavy Skills* list (106); the `process`
  kind table (97) and the `toolkit` kind table (98)
- `skills/TREE.md` — vendor subtree (34-35); the `context-management` (45) and
  `graphviz-tools` (47) rows; the graph section (71-76) if the router row is
  dropped, so the tree keeps describing a skill it still ships
- `skills/VENDOR.md` — the manifest row and the whole prose section (68-92)
- `skills/deep-research/SKILL.md` — the escalation sentence (59), the three
  escalation-table rows (65-67) and the footnote (69); keep `deep-research`
  as the single research path and state the contradiction-handling rule inline
- `skills/evals/routing-smoke.md` — the `deep-research vs hyperresearch`
  section (115-117) and the `knowledge-graph` near-miss (73)
- `skills/agent-memory/SKILL.md` — drop the graph cross-reference (40, 50, 71)
- `skills/context-management/SKILL.md` — deleted with the skill
- `README.md` — quick-start step 1 (18-19): keep `git submodule update` but
  drop `(вендорные скиллы и ...)` from its comment, since `SDK_cLAB` is still a
  submodule; remove step 3 (25-26, `vendor link`) and renumber; the `research/`
  folder row (76); the vendor list (163-165); the "Про hyperresearch
  отдельно" section (203-209); the vendor-update and vendor-add sections
- `.gitmodules` — the `agents-workflow/vendor/hyperresearch` entry

Demote, do not delete:

- **`knowledge-graph`** stays. It is load-bearing infrastructure, not a routable
  intent: `skill-forge.py register` rebuilds it and exposes `--no-graph`,
  `graph_extract.py` parses the ROUTER table and the VENDOR manifest,
  `AUTHORING.md:41` requires editing it to add a hub edge, `spec-workflow:57`
  uses it as a drift check, and `evals/` uses `graph_query.py route` as its
  executable routing proxy. Drop the *router row*; keep the scripts.

## Alternatives considered

- **Unlink `hyperresearch` but keep the submodule.** Rejected on the user's
  explicit decision. Keeping a submodule that cannot run in this checkout (no
  installed Python package, 9 unrendered templates) leaves permanent dead weight
  in `.gitmodules`, and a re-add should not be blocked by a stale pin.
- **Drop `knowledge-graph` as well.** Rejected: it is load-bearing for
  `skill-forge.py register`, `graph_extract.py`'s ROUTER and VENDOR parsing, the
  `AUTHORING.md` hub-edge workflow, `spec-workflow`'s drift check, and the
  `evals/` routing proxy. It is infrastructure, not an intent.
- **Drop `adr-audit`.** Rejected: the decisions it captures are exactly the ones
  this project is about to make (R18, R20, R22, R21).
- **Keep only the 10 placeholder-free vendor files.** Rejected: the placeholders
  are upstream's rendering contract, and the flat layout cannot express partial
  vendoring. Either the pipeline is renderable or the step files are noise.

## Risks

- **Routing regression.** Removing a router row shifts every neighbouring intent,
  and routing is model-dependent. *Mitigation:* after the purge, run
  `graph_query.py route` against every remaining row and the
  `routing-smoke.md` triggers, and record host and model with each result — an
  unrecorded run is not a result.
- **Graph rebuild failure.** `graph_extract.py` reads the VENDOR manifest and
  each skill's `metadata.hub`; a stale row or a dangling hub makes
  `graph_build.py` error rather than warn. *Mitigation:* purge `VENDOR.md` rows
  and any `metadata.hub` value before rebuilding, and treat a rebuild error as
  a missing purge, not as a graph bug.
- **Orphaned `--dot` flags** on `graph_query.py` and `graph_build.py`.
  Accepted collateral, recorded in Constraints; they still emit valid DOT.
- **Over-pruning.** `graphviz-tools` and `context-management` were judged from
  usage evidence, and neither has been used yet. *Mitigation:* both are
  single-command re-adds via `skill-forge`, and nothing tracked depends on their
  absence.

## Constraints

- `docs/` is human-authored and is not touched.
- `prompts/` is a verbatim archive and is not edited, including the
  2026-09-18 entry that references hyperresearch.
- `research/` and `agent-memory/` keep their historical records of the
  superseded runs.
- `agent-memory/.cache/graph.json` is a generated cache: rebuild it, never
  hand-edit it. With no vendor surfaces it loses 19 `skill:hyperresearch*` nodes.
- Kotlin, compiler-engineering, document-intelligence, deep-research,
  software-craft, spec-workflow, brainstorming, code-review, refactoring,
  agent-memory, skill-forge, project-workflow, adr-audit and git-workflow all
  stay: each maps onto R13-R22, onto `docs/vendor/`, or onto bundle upkeep.
- `adr-audit` is retained **despite** `adrs/` never having been created. It is
  kept because the decisions it captures are the ones this project is about to
  make: the module system (R18), the LLVM IR and DWARF emission strategy
  (R20, R22), and the three build profiles (R21). Recorded here so a later
  pass does not re-open it on the same `adrs/` evidence.
- Dropping `graphviz-tools` orphans the `--dot` flags on `graph_query.py` and
  `graph_build.py`. Accepted: they still emit valid DOT, and the plain-text
  query modes are unaffected.
- No new runtime dependency is introduced.

## Verification

- `vendor status` reports no vendors; `vendor list` drops from 19 to 0.
- `git submodule status` no longer lists hyperresearch; `docs/vendor/SDK_cLAB`
  is untouched and still initialised.
- `agents status` still reports every host linked.
- `validate` passes on every edited skill.
- `graph_build.py` rebuilds with no dangling `part-of` edge and no
  `skill:hyperresearch*` node.
- `graph_query.py route` resolves every remaining ROUTER row to a present
  `SKILL.md`.
- A grep for `hyperresearch`, `graphviz` and `context-management` finds no live
  reference outside `research/`, `agent-memory/`, `prompts/` and the historical
  `specs/2026-10-05-drop-ui-skills.md`.
- Summed frontmatter descriptions drop from 17847 to 8093 chars across
  17 surfaces (~4461 to ~2023 tokens).
- `skills/adr-audit/SKILL.md` still resolves and `validate` passes on it.

## Acceptance criteria

- No `hyperresearch` surface, submodule entry, or manifest row survives.
- No `graphviz-tools` or `context-management` `SKILL.md` exists.
- `adr-audit` remains registered, routable, and validated.
- Every remaining router, tree and hub target resolves to a present `SKILL.md`.
- The retained skills cover R13-R22; the routing table in `ROUTER.md` carries a
  row naming the absence of a firmware/embedded skill, as it does now.
- Re-adding any removed authored skill needs only `skill-forge`. Re-adding
  `hyperresearch` additionally needs the submodule command, and its step files
  are only readable as procedures once upstream `hyperresearch install` has
  rendered them.