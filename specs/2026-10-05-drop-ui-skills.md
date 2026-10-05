# R-SKILLS-3: Drop UI/UX skills

## Problem

The project is a compiler for an embedded language: Kotlin + ANTLR4 (R13),
LLVM-IR to `llc` to `.bin` (R14), `flash`/`clab`/`qemu` profiles (R15), DWARF +
gdb (R16). The requirements contain no UI, no web frontend, and no motion work.
The bundle still carried a full UI/UX toolchain inherited from another project:
the authored `ui-design` hub plus the whole `vendor/emilkowalski-skills`
submodule (7 web motion/animation skills). Every one of those descriptions is
preloaded metadata on each turn with no matching intent in this repo.

## Approach

- Remove the `ui-design` authored hub and deinit + `git rm` the
  `emilkowalski-skills` submodule, including its `.gitmodules` entry.
- Drop the vendor manifest row and prose section from `skills/VENDOR.md` before
  unlinking, so `vendor unlink` + `vendor link` regenerates the managed
  `.gitignore` block with only the surviving vendor.
- Purge every reference so routing cannot select a skill that no longer exists:
  `AGENTS.md`, `skills/ROUTER.md`, `skills/TREE.md`,
  `skills/project-workflow/SKILL.md`, `skills/software-craft/SKILL.md`,
  `skills/AUTHORING.md` (examples), `skills/evals/routing-smoke.md`, `README.md`,
  and the fallback `part-of` edge list in
  `skills/knowledge-graph/scripts/graph_extract.py`.

## Constraints

- `hyperresearch` stays: it is used by explicit request and its 19 skills are
  local-only surfaces, not committed source.
- Kotlin, compiler-engineering, document-intelligence, and deep-research stay:
  they map directly onto R13-R16 and the `.docx` SDK in `docs/`.
- `.claude/skills` and `.agents/skills` are symlinks to the skills root, so no
  host-surface change is needed.
- `docs/` is human-authored and was not touched.

## Verification

- `vendor status` clean, `list` count drops by 8, `agents status` all linked.
- `validate` passes on every edited skill.
- `graph_build.py` rebuilds without dangling `part-of` edges.
- A grep for the removed names finds no live reference outside historical
  research/eval records.

## Acceptance criteria

- No `ui-design`, `emilkowalski`, or animation-skill surface exists.
- No live router, tree, or hub document names a removed skill.
- Every remaining router target resolves to a present `SKILL.md`.
