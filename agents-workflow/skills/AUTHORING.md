# Skill Authoring Guide

How to add, format, and tool a skill in this repository. Written for AI agents
(Claude, Codex, or any SKILL.md-compatible agent) and humans alike. Based on
the open agent-skills standard (agentskills.io), Anthropic's skill authoring
guidance, OpenAI Codex skills conventions, and published research on skill
libraries (skill shadowing, "less is more" compression effects).

## Contents
- Where skills live and how agents discover them (per-host detail: `AGENT-COMPAT.md`)
- The skill tree: hubs and branches
- Anatomy of a skill
- The description: your routing contract
- Writing the body
- Scripts and tools
- Registration and evaluation
- Checklist

## The skill tree: hubs and branches

Skills are organized as a semantic tree (`skills/TREE.md`): **discipline hubs**
(mega-skills) hold cross-cutting knowledge and route to **branches** (toolkit or
task skills) that add specifics. This is a *map*, not physical nesting - the
agent-skills standard discovers skills as a flat list of `skills/<name>/SKILL.md`,
and a skill cannot call another skill as a function. Composition is by
instruction: a hub body says "settle X here, then apply the branch skill".

Why a tree instead of many independent skills: research on large skill libraries
(SkillRouter; Group of Skills) shows flat exposure of everything worsens
selection (shadowing). Hubs give a small set of clear entry points; branches
stay discoverable but are reached through the hub or by a specific intent.

Rules when adding to the tree:
- **Add a hub** only when there is real cross-cutting knowledge several branches
  share (e.g. a `hardware-interfaces` hub: bus/timing/register conventions -
  inherited by every peripheral driver). Do not create empty hubs to fill a
  diagram.
- **Add a branch** for a concrete toolkit/task (e.g. `spi-driver` under that hub).
  In the branch body's first lines write "Branch of `<hub>`: settle X there,
  then …"; add a row to the hub's branches table; add the `part-of` edge in
  `maintenance/knowledge-graph/scripts/graph_extract.py` and a line in `TREE.md`.
- **Do not pre-create** speculative branches (every UI toolkit, every language).
  Grow the tree on demand by reading `maintenance/skill-forge/SKILL.md` (bundle
  root) when a project needs it - each new top-level skill is preloaded metadata
  and a shadowing risk.

## Where skills live and how agents discover them

- Routed skills: `skills/<name>/SKILL.md` in this repo.
- `optional/<name>/` and `maintenance/<name>/` are deliberately outside
  discovery; they are read explicitly and do not consume the preloaded routing
  budget. Do not add them to `ROUTER.md` or the agent discovery links.
- **Claude** (Claude Code / API skills): metadata (name + description) of every
  skill is pre-loaded; the body is read only when the skill triggers.
- **Codex**: discovers skills in `.agents/skills/` (cwd -> repo root, then
  `$HOME/.agents/skills`), and supports explicit invocation `$skill-name`.
- **GLM coding agents** (Z.ai): run on Anthropic-compatible harnesses (Claude
  Code, OpenCode, OpenClaw) and therefore read the same `.claude/skills/` surface.
- This bundle lives at `agents-workflow/skills/`, which is none of those paths.
  Create every surface once per clone:
  ```bash
  python3 agents-workflow/maintenance/skill-forge/scripts/skill_forge.py agents link
  ```
  It links `.claude/skills` and `.agents/skills` to the bundle (local-only,
  gitignored) and creates the root `CLAUDE.md` pointer. Full matrix of what each
  host supports: [`AGENT-COMPAT.md`](AGENT-COMPAT.md).
- Both agents route the same way: **by frontmatter `description`**. There is
  no other reliable trigger mechanism - write descriptions accordingly.
- `skills/ROUTER.md` is the authored intent index (also parsed by
  `maintenance/knowledge-graph` for `graph_query.py route`). One row per routed
  skill; optional and maintenance tools stay out of it.

## Anatomy of a skill

```
skills/<name>/
  SKILL.md            required - frontmatter + body (read by every agent)
  references/         optional - detail files loaded on demand
  scripts/            optional - executable tools
  assets/             optional - templates, fixtures
  agents/openai.yaml  required in this repo - Codex interface metadata
```

**Agent parity rule:** every skill ships both halves. The SKILL.md body is
agent-neutral (never address "Claude" or "Codex" in it); Codex-specific
presentation lives only in `agents/openai.yaml`:

```yaml
interface:
  display_name: "Git Workflow"                  # human-readable card title
  short_description: "Git and GitHub end-to-end: commits to PRs"   # <= ~60 chars
  default_prompt: "Use $git-workflow to inspect, commit, branch, and open PRs."
```

`skill_forge.py scaffold` generates it; `skill_forge.py validate` fails if it
is missing or if frontmatter `name` differs from the directory name.

Frontmatter. The Agent Skills specification allows six keys; this repo uses four:

```yaml
---
name: my-skill            # = directory name; a-z 0-9 -, <= 64 chars, no doubled hyphen
description: what it does + when to use it + concrete triggers   # <= 1024 chars
compatibility: Requires Graphviz on PATH and Python 3.11+        # only if it needs an environment
license: Apache-2.0
metadata:
  kind: toolkit           # technology | discipline | process | toolkit
  hub: software-craft     # the parent in TREE.md, when the skill is a branch
---
```

- `name` must equal the directory name (a mismatch silently breaks explicit
  invocation and graph tooling - it has happened in this repo).
- Never put angle brackets in `name` or `description`; hosts strip or reject them.
- `metadata.kind` selects the section gate `validate` applies - declare it or the
  skill is validated as a `technology` skill and will fail on missing
  `## Testing` / `## Review Checklist`.
- `compatibility` is **required** for `kind: toolkit` (it wraps an external tool).
- The remaining spec key `allowed-tools`, and every Claude Code extension
  (`disable-model-invocation`, `model`, `context: fork`, `paths`, `hooks`, ...),
  are host-specific: other agents ignore them silently. Keep them out of shared
  skills - see [`AGENT-COMPAT.md`](AGENT-COMPAT.md).

## The description: your routing contract

The description is the **only** thing an agent sees before deciding to load
your skill. Research on 200+ skill libraries shows most selection failures are
*shadowing*: an overlapping description hides the right skill.

Rules:
1. **Third person, what + when + triggers.** "Manages X end-to-end - A, B, C.
   Use when the task touches A, B, or C." Not "I can help with..." / "Helps
   with files".
2. **Unique trigger vocabulary.** Before adding a skill, read every existing
   description (`grep -A2 "^name:" skills/*/SKILL.md`) and remove overlaps.
   One intent -> exactly one skill.
3. **Escape hatches for near-neighbors.** If confusion is likely, say it in
   both descriptions: `code-review` handles review findings while `refactoring` handles
   structural implementation changes.
4. **Watch lexical traps.** Whole words matter ("java" vs "javascript",
   "me" vs "memory"); the graph router matches whole words, but keep
   descriptions unambiguous for LLM routing too.

## Writing the body

- **Target <= 150 lines** (hard ceiling 500). Compressed skills measurably
  outperform verbose ones - cut background, keep instructions.
- **Assume the agent is smart.** Do not explain what a PDF or a PR is.
  Challenge every paragraph: "does this justify its token cost?"
- **One default + escape hatch**, not a menu: "Use X. For edge case Y, use Z."
- **Progressive disclosure:** SKILL.md is the table of contents; details go to
  `references/*.md`, linked **directly from SKILL.md, one level deep** (nested
  reference chains get partially read and silently dropped). Reference files
  over 100 lines start with a `## Contents` list.
- **Match freedom to fragility:** fragile/exact sequences -> numbered steps
  and exact commands, optionally a copyable checklist; judgment tasks ->
  heuristics, not scripts.
- **Consistent terminology** (one term per concept), no time-sensitive facts
  (move deprecated behavior to an "old patterns" note), concrete examples over
  abstract descriptions.
- Use forward slashes in all paths - Windows-style paths break on other
  platforms.

## Scripts and tools

Write a script when the operation is deterministic, fragile, or token-heavy;
prefer plain instructions otherwise (instruction-only skills are the default).

- **Python stdlib, cross-platform.** No per-skill PowerShell/bash wrappers -
  32 identical `*-tool.ps1` wrappers were deleted from this repo as pure noise.
- **Solve, don't punt:** handle missing files, permissions, and bad input in
  the script with actionable messages ("Field 'x' not found. Available: a, b,
  c"), instead of letting the agent guess.
- **No voodoo constants:** every timeout/limit gets a one-line justification.
- **State execution intent** in SKILL.md: "Run `scripts/scan.py` to X"
  (execute - output only enters context) vs "See `scripts/scan.py` for the
  algorithm" (read as reference).
- **Plan-validate-execute** for batch or destructive operations: emit a plan
  file, validate it with a script, only then apply.
- List required third-party packages explicitly; prefer stdlib-only.

## Registration and evaluation

1. **Evals first.** Write 2-3 trigger prompts + 1 near-miss into
   `skills/evals/routing-smoke.md` *before* writing the body - if you cannot
   phrase distinct triggers, the skill overlaps an existing one; extend that
   one instead.
2. Scaffold and validate: `python maintenance/skill-forge/scripts/skill_forge.py
   scaffold <name>` then `validate <name>` (domain skills should be
   evidence-backed - see the skill-forge maintenance guide for the research step).
3. Register: `skill_forge.py register <name> --intent "<intent phrase>"` -
   adds the ROUTER.md row and rebuilds the knowledge-graph cache. For process
   skills, add the ROUTER.md row by hand.
4. **Shadowing check:** run
   `python maintenance/knowledge-graph/scripts/graph_query.py route "<each trigger>"`
   and confirm your skill is top-1; record results as in
   `skills/evals/2026-07-06-routing-selfcheck.md`.
5. Iterate from observation: watch a real session use the skill; note missed
   references, ignored sections, wrong triggers; fix the description first,
   the body second.

## Checklist

- [ ] `name` = directory name, lowercase-hyphens
- [ ] Description: third person, what + when + triggers, no overlap with any
      existing skill (grep them), escape hatches for near-neighbors
- [ ] Body <= 150 lines; references one level deep; TOC in refs > 100 lines
- [ ] One default per decision, escape hatches instead of option menus
- [ ] Scripts: stdlib Python, cross-platform, verbose errors, no magic numbers
- [ ] Execution intent explicit (run vs read) for every script
- [ ] ROUTER.md row added; routing-smoke fixtures added; shadowing check green
- [ ] Agent parity: SKILL.md body is agent-neutral (no host tool names);
      `agents/openai.yaml` present (display_name, short_description,
      default_prompt with `$<name>`)
- [ ] Frontmatter: `metadata.kind` declared; `compatibility` set if the skill
      needs a tool or package; no host-specific keys
- [ ] `skill_forge.py validate <name>` passes with no errors
- [ ] `skill_forge.py agents status` shows every surface linked

## Vendor skills (external skill sets as git submodules)

Everything above is for skills *authored in this repo*. To bring in an external
skill set **unchanged** (e.g. a community collection that already follows the
`skills/<name>/SKILL.md` standard), vendor it as a git submodule instead of
copying it. Full instructions: [`VENDOR.md`](VENDOR.md). Summary:

- Add the submodule under `vendor/<src>/` and register one row in `VENDOR.md`
  (submodule path, upstream, commit, tree parent).
- `skill_forge.py vendor link` surfaces each upstream `skills/<name>/` into the
  flat `skills/<name>/` as a directory junction (Windows) or symlink (POSIX),
  and manages a block in `.gitignore` so the links stay local-only.
- No discovery-logic change: agents and the graph find vendor skills via the
  standard `skills/*/SKILL.md` glob; `graph_extract.py` adds `part-of` edges
  from VENDOR.md.
- Vendor skills are **exempt** from the section-template and `agents/openai.yaml`
  checks above (the upstream repo controls that content); `validate` runs a
  relaxed gate for them. The one shared hard rule still applies: frontmatter
  `name` must equal the directory name.
