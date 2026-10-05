# Context

## Task

Remove the UI/UX skills from the bundle (approved plan: "Удали UI UX скиллы").

## Starting state

- 46 skills: 20 authored + 26 vendor surfaces.
- Two vendor submodules registered: `emilkowalski-skills` (7 web motion skills)
  and `hyperresearch` (19 pipeline skills).
- Working tree already dirty in `docs/` (4 files deleted, `requirements.md` and
  `syntax.md` untracked) - human-authored, left untouched and NOT committed.

## Why UI was removable

`docs/requirements.md` describes a compiler for an embedded language:
Kotlin + ANTLR4 (R13), LLVM-IR -> `llc` -> `.bin` (R14), flash/clab/qemu
profiles (R15), DWARF + gdb (R16). No UI, no web frontend. The only UI-adjacent
line is "Отладка с помощью редакторов кода (с плагином) - не готово", which is an
LSP plugin, not a design surface.

## Removed (8 skills)

- authored hub `ui-design` (`git rm -r`)
- `emilkowalski-skills` submodule: `emil-design-eng`, `apple-design`,
  `review-animations`, `improve-animations`, `find-animation-opportunities`,
  `animation-vocabulary`, `pick-ui-library`

## Kept, with reason

- `hyperresearch` (19): user requests it explicitly by name; its surfaces are
  local-only and never committed.
- `kotlin-best-practices` (R13), `compiler-engineering` (R13/R14),
  `document-intelligence` (`.docx` SDK in `docs/`), `deep-research` (R14-R16
  format/protocol evidence).
- All process/knowledge infrastructure.

## Files edited

`skills/VENDOR.md` (manifest row + prose section + cross-reference in the
functional caveat), `.gitmodules`, `skills/ROUTER.md` (UI/UX section, Skill
Kinds table), `skills/TREE.md` (ascii tree, how-to, part-of note),
`agents-workflow/AGENTS.md` (hub list, vendor list, UI sentence),
`skills/project-workflow/SKILL.md`, `skills/software-craft/SKILL.md`,
`skills/AUTHORING.md` (hub examples retargeted to a firmware example),
`skills/evals/routing-smoke.md` (two sections removed, one trigger retargeted
to the build profiles), `README.md`,
`skills/knowledge-graph/scripts/graph_extract.py` (fallback part-of tuple).

## Spec

`specs/2026-10-05-drop-ui-skills.md` (R-SKILLS-3), indexed in `specs/spec.md`.
