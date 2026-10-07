# Summary

## Outcome

R-SKILLS-4 executed as specified. **38 -> 17 surfaces**; preloaded frontmatter
metadata **17847 -> 8062 chars (~4461 -> ~2015 tokens), a 45% cut**.

## Removed

- **`vendor/hyperresearch`** (19 surfaces + the submodule itself):
  `vendor unlink` (19 symlinks + the managed `.gitignore` block), then
  `git submodule deinit` + `git rm`, then the `.gitmodules` entry.
  `.gitmodules` now contains only `docs/vendor/SDK_cLAB`.
- **`graphviz-tools`**: `SKILL.md`, `agents/openai.yaml`,
  `references/official-graphviz-guidance.md`, 4 scripts (`gv_render.py`,
  `gv_annotate.py`, `gv_compose.py`, `gv_templates.py`).
- **`context-management`**: `SKILL.md`, `agents/openai.yaml`.

## Demoted, not removed

- **`knowledge-graph`** keeps all 6 scripts and its `SKILL.md`; only its
  *router row* went. `ROUTER.md`, `TREE.md` and `AGENTS.md` now state that it is
  bundle infrastructure, not a routed intent.

## Files edited (14)

`AGENTS.md`, `CLAUDE.md`, `README.md`, `.gitmodules`,
`agents-workflow/.gitignore`, `agents-workflow/AGENTS.md`,
`skills/ROUTER.md`, `skills/TREE.md`, `skills/VENDOR.md`,
`skills/deep-research/SKILL.md`, `skills/agent-memory/SKILL.md`,
`skills/adr-audit/SKILL.md`, `skills/refactoring/SKILL.md`,
`skills/code-review/references/deep-audit.md`,
`skills/evals/routing-smoke.md`,
`skills/knowledge-graph/references/data-model.md`,
`skills/knowledge-graph/scripts/graph_build.py`,
`skills/knowledge-graph/scripts/graph_query.py`.

## Collateral fixed (not in the original purge list)

Removing `context-management` orphaned more than the router row; each of these
would have dangled:

- `agent-memory/SKILL.md` **frontmatter description** told the agent to "use
  context-management instead" — preloaded metadata naming a dead skill. Rewrote
  to absorb the durable-topic intent.
- `graph_build.py` and `graph_query.py` both hardcoded
  `agent-memory + context-management` in their baseline output.
- `adr-audit`, `refactoring` and `code-review` all instructed writing into
  `.agents/context/<...>/`, a directory no skill now creates. Retargeted to the
  session's `context.md` / `summary.md` / `adrs/`.
- Root `AGENTS.md` and `CLAUDE.md` both listed `.agents/context/` as a directory
  the agent must create.

## Deliberate scope limit

The `context` **graph corpus** (`graph_extract.py` scanning `.agents/context/`)
was left working and documented as dormant, rather than deleted. It skips the
directory silently when absent, so it costs nothing, and restoring the directory
later needs no code change. Deleting it would have touched `graph_core.py` node
shapes and the edge table for no user-visible gain.

## Verification (all passed)

- `vendor status` -> "No vendors registered in skills/VENDOR.md".
- `agents status` -> `.claude/skills`, `.agents/skills` linked; `CLAUDE.md` present.
- `git submodule status` -> only `docs/vendor/SDK_cLAB` at `430df58`.
- `skill_forge.py validate` -> OK on all 17 skills, including the retained
  `adr-audit`.
- `graph_build.py` -> 256 nodes, `skill=17` (was 38), **no** `skill:hyperresearch*`,
  `part-of=5` unchanged, no dangling edge.
- `graph_query.py route` -> baseline now reads `prompt-archive + agent-memory`;
  "LLVM IR emission for Cortex-M" -> `compiler-engineering`;
  "read the STM32 pin assignment from a datasheet" -> `document-intelligence`.
- Every skill named in `ROUTER.md` resolves to a present `SKILL.md`.
- Final grep: only deliberate explanatory notes + preserved dated eval records.
- `docs/` untouched; `git lfs ls-files` still 14.

## Spec

`specs/2026-10-07-prune-skills.md` (R-SKILLS-4), indexed in `specs/spec.md` with
a changelog entry, same change set as required by the index rule.

## Not committed

Working tree left staged-but-uncommitted. Prior sessions treated "сделай коммит"
as its own explicit request.

## Next

R-SKILLS-5 (already named in Non-goals): `llvm-ir-backend`,
`embedded-bare-metal`, `conformance-testing` — mapped to R18, R20-R22, R1-R18/R12.
Decide separately whether `issue-workflow` and `prompt-archive` earn their cost.