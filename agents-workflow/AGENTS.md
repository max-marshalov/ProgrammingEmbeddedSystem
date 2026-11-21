# AGENTS.md

Contract for any AI agent working in this repository. Codex loads this file
natively; Claude Code (and GLM coding agents running on a Claude-compatible
harness) load it via the project-root `CLAUDE.md` pointer. All rules and skills
below are agent-neutral - "the agent" means whichever model is running. Per-host
discovery paths, frontmatter portability, and GLM notes:
[`skills/AGENT-COMPAT.md`](skills/AGENT-COMPAT.md).

## Repo layout

```
docs/                     <- HUMAN-ONLY source material; the agent never writes here
agents-workflow/          <- skill bundle inside ProgrammingEmbeddedSystem
  skills/                 <- all skills (tracked in git)
  vendor/                 <- external skill sets as git submodules (tracked)
  AGENTS.md               <- this contract (tracked in git)

  agent-memory/           <- LOCAL: session memory (gitignored)
  knowledge-base/         <- LOCAL: accumulated research library (gitignored)
  specs/                  <- LOCAL: implementation specs (gitignored)
  .agents/                <- LOCAL: topic context files (gitignored)

prompts/                  <- TRACKED: verbatim prompt archive; router is generated locally
```

The four local dirs are created during work and must never be committed here.
Project memory, specs and research live at the ProgrammingEmbeddedSystem root.
The bundled search/graph helpers currently index the bundle directory; use `rg`
from the project root to retrieve project-local memory, specs and docs.

## 1. Session start

0. Apply `prompt-archive` to every new user message before substantive repo
   writes. Write the exact user text to
   project-root `prompts/YYYY-MM-DD/HHMMSS-<hash>.md`; the helper rebuilds
   `prompts/ROUTER.md`. Never archive non-user messages.
1. Paths below are relative to `agents-workflow/` unless stated otherwise.
   Run Python helper commands from that directory. Skim `skills/ROUTER.md` and pick skills by their frontmatter descriptions.
2. For non-trivial or resumed work, check the project-root `agent-memory/LATEST.md`
   (generated locally; if absent, run `memory_views.py` or `repo_search.py recent`); when useful,
   pull adjacent context: `python skills/knowledge-graph/scripts/graph_query.py related "<keywords>" --hops 2`.
3. Check `knowledge-base/` before any web research - it accumulates prior findings.

## 2. Scaling rules

| Task | Process |
|---|---|
| Tiny (typo, comment, one obvious line) | Just do it. `agent-memory` stub (`notes.md`) at most. No spec, no brainstorming. |
| Non-trivial (behavior change, multi-file, real risk) | Spec before code (`spec-workflow`), memory session, domain skill. |
| Any tracked feature/fix (an issue exists or should exist) | `issue-workflow` owns capture, DoD, execution, PR, and report; `git-workflow` supplies Git/GitHub mechanics. |
| Multiple plausible designs | `brainstorming` before implementation. |
| Uncertain technical claims (hardware, protocols, library APIs) | `deep-research`; trust order: official docs -> upstream source -> maintainers -> registries -> Q&A -> web. |
| Behavior/`specs/` changed | Add the changelog entry to the changed spec; regenerate `specs/INDEX.md`. |
| High-impact change | `code-review` self-check before delivering. |

Memory cadence: write at task start, on major pivots, and before the final
response - not after every tool call. Session dir:
`agent-memory/sessions/YYYY-MM-DD-short-task-slug/`.

## 3. Required Skill Combinations

| Task type | Skills |
|---|---|
| Every repository turn | `prompt-archive` |
| Non-trivial implementation | `agent-memory` + `issue-workflow` + available domain skill + `spec-workflow` + `git-workflow` |
| Research-first implementation | `agent-memory` + `deep-research` + domain skill + `spec-workflow` |
| Review-only | `agent-memory` + `code-review` + `git-workflow` |

## 4. Skills

All skills: `skills/<name>/SKILL.md`. Routing table: `skills/ROUTER.md`.
The skills are organized as a tree of **discipline hubs** (mega-skills) and
**toolkit/task branches** - full map: [`skills/TREE.md`](skills/TREE.md).
Start at a hub for broad work, go straight to a branch for specific intent.

- **Root hub:** `project-workflow` (app lifecycle, living docs, codebase scan)
- **Software-craft hub:** `software-craft` -> `kotlin-best-practices`,
  `compiler-engineering`; quality branches: `code-review`, `refactoring`
- **Specs & research:** `spec-workflow`, `brainstorming`, `deep-research`, `adr-audit`
- **Delivery:** `issue-workflow`, `git-workflow`
- **Process & knowledge:** `prompt-archive`, `agent-memory`, `document-intelligence`,
  `skill-forge`

Kotlin and compiler engineering, including ANTLR4, have dedicated skills. Other missing language,
framework, and firmware specializations use `software-craft` plus official
technical evidence; use `skill-forge` when adding one is part of the task.

`knowledge-graph` is deliberately absent from this list. It is bundle
infrastructure, not a routed intent: `skill_forge.py register` rebuilds it,
`graph_extract.py` parses `skills/ROUTER.md` and the VENDOR manifest through it,
and `graph_query.py route` is the executable check that every router row
resolves. Use its scripts as tools; do not route user requests to it.

### Vendor skills (external skill sets as git submodules)

The machinery for vendoring stays; no vendor is currently registered. Surface
with `git submodule update --init --recursive` then `skill_forge.py vendor link`;
full detail in [`skills/VENDOR.md`](skills/VENDOR.md). Two upstream layouts:
`dir` (`<root>/<name>/SKILL.md`, junction-surfaced, live) and `flat`
(`<root>/<name>.md`, Claude-Code files, symlink on POSIX / copy on Windows).
Vendor skills are indexed and routable like authored skills; exempt from the repo
authoring template.

The `hyperresearch` pipeline (19 surfaces) was removed by R-SKILLS-4: it
consumed 49% of the preloaded routing budget for a pipeline that never ran in
this checkout, and 9 of its surfaces shipped unrendered `<< p.x >>` templates.
`docs/vendor/SDK_cLAB` is a submodule but is source material, not a skill vendor.

Adding or changing a skill: follow [`skills/AUTHORING.md`](skills/AUTHORING.md),
then `skill_forge.py validate <name>` (spec limits + the section gate for the
skill's `metadata.kind`) and `skill_forge.py agents status`.

Vendoring an external skill set as a git submodule: follow
[`skills/VENDOR.md`](skills/VENDOR.md) (`skill_forge.py vendor link` surfaces
submodule skills into the flat `skills/<name>/` discovery).

## 5. Task FSM Lifecycle

```
capture -> status:backlog -> (DoD ready) -> status:todo -> execute -> status:in-progress
                                     [branch + task log + spec + tests + code + PR]
                                                  -> PR review -> status:done
```

Handled end-to-end by `issue-workflow`; use `git-workflow` for the underlying
branch, commit, issue, and PR operations. Local maintenance without a tracked
issue can still use a local task/spec. Branch naming: `<type>/<area>-<issue>-<slug>`.
Every agent-authored PR includes: `Fixes #<n>` - `Spec: R-XXX` - `Tasks Log:
tasks/T-YYYYMMDD-<slug>.md` - `Why: ...` - `Model: <exact model id>` (use `Models: <id-1>,
<id-2>` when several agents contributed). Every agent-authored issue body carries
the same model line. If the runtime exposes no identifier, write
`Model: unknown (<harness>)`; never guess.

## 6. Permission Boundaries

- **Always:** record any spec change in that spec's changelog; record durable
  decisions in memory for non-trivial work. Create the generated layer
  yourself when the work calls for it - `specs/`, `adrs/`, `agent-memory/`,
  `research/`, `knowledge-base/`, `prompts/`, `tasks/` - and regenerate their
  local indexes instead of editing them.
- **Never write to `docs/`:** it is human-authored source material (datasheets,
  SDK exports, language references, requirements). Read and cite it by file; a
  section or clause number may be cited only for a document marked stable -
  `language_spec.md`, `stdlib_spec.md` and `requirements.md` are not yet stable.
  Never edit, reformat, extend, or delete a file there. Report suspected errors in
  the response or in `specs/` instead.
- **Ask first:** schema/API contract changes; new dependencies; force-push;
  anything affecting shared state.
- **Never:** commit secrets; hard reset or discard without explicit request;
  commit `agent-memory/`, `specs/`, `knowledge-base/`, `.agents/` to this repo.

## 7. Key Commands

```bash
# Memory & graph retrieval
python skills/agent-memory/scripts/repo_search.py recent --corpus all --top 8
python skills/knowledge-graph/scripts/graph_query.py related "keywords" --hops 2
python skills/knowledge-graph/scripts/graph_query.py route "intent"

# Baseline prompt archive (one file per message; rebuilds prompts/ROUTER.md)
python skills/prompt-archive/scripts/archive_prompt.py --input /path/to/prompt.txt

# Research
python skills/deep-research/scripts/deep_research.py search "question" --preset general

# Routing validation (knowledge-graph is infrastructure; use it as a tool)
python skills/knowledge-graph/scripts/graph_build.py
python skills/knowledge-graph/scripts/graph_query.py route "intent"

# Vendor skills (external skill sets as git submodules)
git submodule update --init --recursive
python skills/skill-forge/scripts/skill_forge.py vendor link     # surface vendored skills
python skills/skill-forge/scripts/skill_forge.py agents link     # .claude/skills + .agents/skills + CLAUDE.md
python skills/skill-forge/scripts/skill_forge.py agents status   # verify per-host discovery
```

Routing smoke tests: `skills/evals/routing-smoke.md` - verify skill selection
stays correct after editing skills or descriptions.
