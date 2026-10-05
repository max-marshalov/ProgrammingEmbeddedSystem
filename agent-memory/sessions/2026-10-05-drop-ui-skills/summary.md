# Summary

## Delivered

Removed the UI/UX toolchain: the `ui-design` authored hub and the whole
`emilkowalski-skills` submodule (7 skills). 46 -> 38 skills, 2 vendors -> 1.

Order used (matters):
1. Drop the manifest row + prose section from `skills/VENDOR.md`.
2. `vendor unlink` (removes all surfaces, empties the managed `.gitignore` block)
   then `vendor link` (recreates only `hyperresearch`, rewrites the block).
3. `git submodule deinit -f` + `git rm -f` + `rm -rf .git/modules/...`.
4. `git rm -r agents-workflow/skills/ui-design`.
5. Purge every reference so routing cannot target a missing skill.

Editing the manifest *before* unlinking is what makes `vendor unlink` +
`vendor link` a valid single-vendor removal; `vendor unlink` has no per-vendor
mode.

## Verified

- `vendor status`: only `hyperresearch`, all 19 surfaced, no errors.
- `list`: 38 skills.
- `agents status`: `.claude/skills`, `.agents/skills`, `CLAUDE.md` all fine -
  they are symlinks to the skills root, so no host change was needed.
- `validate` OK on project-workflow, software-craft, deep-research,
  kotlin-best-practices, compiler-engineering.
- `graph_build.py`: 38 skill nodes, 24 `part-of` edges, no dangling edges.
- Grep for all 8 removed names across AGENTS/CLAUDE/README/skills: no live hit
  (only the historical eval records dated 2026-07-06 / 2026-09-18 remain, which
  are a record of past runs).
- All 34 backticked names in ROUTER.md resolve to a present SKILL.md.

## Not committed

Left for the user: the change is staged/unstaged in the working tree, and the
pre-existing `docs/` edits (4 deletions, 2 new files) are deliberately excluded
from any skill commit.
