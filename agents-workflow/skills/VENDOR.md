# Vendor Skills

External skill sets, vendored as **git submodules** under `vendor/` and surfaced
into the flat `skills/<name>/SKILL.md` discovery that every agent and every
graph tool already uses. Vendor skills keep their upstream SKILL.md verbatim;
this repo only declares *where they live* and *where they attach in the tree*.

Companion to `skills/AUTHORING.md` (rules for authored skills) and
`skills/TREE.md` (the skill tree). Surfacing is automated by
`skills/skill-forge/scripts/skill_forge.py vendor ...`.

## How it works

1. The external repo is a git submodule, checked out at the path in the table.
2. `skill_forge.py vendor link` surfaces each upstream skill so it appears at
   `skills/<name>/SKILL.md`, and maintains a managed block in `.gitignore` so the
   surfaces are local-only (never committed). Two upstream layouts are supported:
   - **`dir`** - upstream ships `skills/<name>/SKILL.md` (one dir per skill).
     Surfaced as a **directory junction** (Windows; no admin) or **symlink**
     (POSIX). *Live*: reflects upstream changes immediately.
   - **`flat`** - upstream ships `<name>.md` files directly (Claude Code skill
     format, no per-skill dir). Surfaced as a per-skill `skills/<name>/` dir whose
     `SKILL.md` is a **symlink** (POSIX, live) or a **copy** (Windows; point in
     time - re-run `vendor link` after an upstream bump to refresh).
3. Because every surface sits at `skills/<name>/SKILL.md`, it is discovered by
   agents (Claude Code / Codex / opencode) and by the graph and `skill_forge`
   exactly like an authored skill - no discovery-logic change needed.
4. The graph attaches each vendor skill to its declared `Tree parent` via a
   `part-of` edge (see `graph_extract.py`).

Vendor skills are **exempt** from this repo's authoring checks that assume the
upstream repo controls the content (`agents/openai.yaml`, the section template,
`<= 150 lines`). `skill_forge.py validate` runs a relaxed gate for them. They
still obey the one hard rule both layouts share: frontmatter `name` == the
surface directory name (the upstream skills already do).

## Setup (after clone)

Run from the ProgrammingEmbeddedSystem project root:

```bash
git submodule update --init --recursive
python3 agents-workflow/skills/skill-forge/scripts/skill_forge.py vendor link
```

The root `.gitmodules` registers `agents-workflow/vendor/...`; the manifest
below uses paths relative to the bundle (`agents-workflow/`). The bundle is
not a separate Git repository. Python commands using `skills/...` elsewhere
in this document assume `cd agents-workflow`.

To update a vendor, check out the selected revision under `agents-workflow/vendor/<src>`,
update the manifest commit, and stage the gitlink in the project repository.
Run `vendor unlink` before changing revisions, then `vendor link` to recreate
the skill surfaces (including removal of obsolete skills).

## Registered vendors

The table below is the machine-readable manifest: `skill_forge.py vendor` and
`graph_extract.py` parse every row whose first cell starts with `vendor/`.
`Skills root` is the path *inside* the submodule where skills live; `Layout` is
`dir` (`<root>/<name>/SKILL.md`) or `flat` (`<root>/<name>.md`). Skill names are
auto-discovered, so an upstream add needs no edit here.

| Submodule path | Upstream | Commit | Tree parent | Skills root | Layout |
|---|---|---|---|---|---|
| `vendor/emilkowalski-skills` | https://github.com/emilkowalski/skills.git | `e695d13` | `ui-design` | `skills` | `dir` |
| `vendor/hyperresearch` | https://github.com/jordan-gibbs/hyperresearch.git | `d3011f2` | `deep-research` | `src/hyperresearch/skills` | `flat` |

## emilkowalski-skills - "Skills for Design Engineers"

Web UI polish, animation, and motion craft distilled from work at Vercel and
Linear (Emil Kowalski). Attached as a branch group under the `ui-design` hub:
settle the *UX* with `ui-design`, then apply these for the *web motion/polish
layer*. They are web-targeted (CSS/Motion/Framer Motion, Pointer Events); pair
with a toolkit/language skill for non-web stacks.

| Skill | Role |
|---|---|
| `emil-design-eng` | The hub of this set: animation + component design philosophy |
| `apple-design` | Apple's fluid-interface principles translated for the web |
| `review-animations` | Flag-by-default review of animation/motion code |
| `improve-animations` | Codebase-wide motion audit -> prioritized, self-contained fix plans |
| `find-animation-opportunities` | Where to add motion (and where not to) |
| `animation-vocabulary` | Vague effect description -> exact term (reverse glossary) |
| `pick-ui-library` | Curated, opinionated library picker for frontend tasks |

`review-animations` and `pick-ui-library` carry `disable-model-invocation: true`
in their upstream frontmatter (opt-in / explicit invocation only).

## hyperresearch - "Agent-driven deep research harness"

A tier-adaptive 16-step deep-research pipeline (`light` / `full` /
`dissertation`) that turns one prompt into an adversarially-audited report with
full source provenance, backed by a persistent searchable vault (Jordan Gibbs).
Attached under `deep-research` as a *heavy, audited* alternative to this repo's
lightweight builtin `deep-research` skill. The entry skill `hyperresearch` is a
**router**; the other 18 are its pipeline steps.

| Skill | Role |
|---|---|
| `hyperresearch` | Entry/router: classifies tier, then invokes each step in order |
| `hyperresearch-1-decompose` ... `hyperresearch-16-readability-audit` | The 16 pipeline steps (width sweep, loci analysis, depth investigation, triple draft, synthesize, critics, patcher, cite-check, polish, readability audit, ...) plus `1-5-chapter-partition` (dissertation) and `14-5-cite-check` |

> **Template caveat:** the surfaced files are the package's *templates*, not
> rendered skills. Nine of them still contain scale-profile placeholders such as
> `<< p.source_target >>` / `<< p.time_estimate >>`, which the upstream
> `hyperresearch install` / `hyperresearch profile use <gear>` renders into a
> vault's own `.claude/skills/`. An agent reading a surfaced step therefore sees
> the procedure correctly but sees placeholders where the source/word/time budgets
> should be - substitute the numbers from the chosen gear, or run `install` into
> the project to get rendered copies.

> **Functional caveat:** unlike `emilkowalski-skills` (self-contained advice),
> the hyperresearch skills are *procedures* that drive the `hyperresearch` CLI
> and a roster of Claude Code subagents against a research vault. To actually
> *run* the pipeline you must install the vendored package
> (`pip install -e vendor/hyperresearch` into the target project) and run it via
> Claude Code. Surfacing them here makes them **indexed and routable** (and lets
> an agent read any step's procedure); it does not by itself execute a research
> run. For everyday evidence lookups, prefer the builtin `deep-research`.

## Commands

```bash
skill_forge.py vendor list      # show vendored skills + link status
skill_forge.py vendor link      # create junctions/symlinks, update .gitignore
skill_forge.py vendor unlink    # remove the links (submodule stays)
skill_forge.py vendor status    # submodule + link health check
```
