# Vendor Skills

External skill sets, vendored as **git submodules** under `vendor/` and surfaced
into the flat `skills/<name>/SKILL.md` discovery that every agent and every
graph tool already uses. Vendor skills keep their upstream SKILL.md verbatim;
this repo only declares *where they live* and *where they attach in the tree*.

Companion to `skills/AUTHORING.md` (rules for authored skills) and
`skills/TREE.md` (the skill tree). Surfacing is automated by
`maintenance/skill-forge/scripts/skill_forge.py vendor ...`.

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
python3 agents-workflow/maintenance/skill-forge/scripts/skill_forge.py vendor link
```

The root `.gitmodules` registers `agents-workflow/vendor/...`; the manifest
below uses paths relative to the bundle (`agents-workflow/`). The bundle is
not a separate Git repository. Python commands using `skills/...` or
`maintenance/...` elsewhere in this document assume `cd agents-workflow`.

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

No vendors are currently registered. To add one: `git submodule add <url>
vendor/<name>`, add its row to the table below, then `vendor link`.

| Submodule path | Upstream | Commit | Tree parent | Skills root | Layout |
|---|---|---|---|---|---|

## Commands

```bash
skill_forge.py vendor list      # show vendored skills + link status
skill_forge.py vendor link      # create junctions/symlinks, update .gitignore
skill_forge.py vendor unlink    # remove the links (submodule stays)
skill_forge.py vendor status    # submodule + link health check
```
