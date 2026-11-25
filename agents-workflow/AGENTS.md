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
  skills/                 <- routed skills (tracked in git)
  optional/               <- skills read explicitly, not discovered
  maintenance/            <- skill/graph tooling, not routed
  vendor/                 <- external skill sets as git submodules (tracked)
  AGENTS.md               <- this contract (tracked in git)

  agent-memory/           <- LOCAL: session memory (gitignored)
  knowledge-base/         <- LOCAL: accumulated research library (gitignored)
  specs/                  <- LOCAL: implementation specs (gitignored)
  .agents/                <- LOCAL: topic context files (gitignored)

prompts/                  <- TRACKED historical prompt archive; no automatic capture
```

The local dirs are created during work and must never be committed here.
Project memory, specs, ADRs and research live at the ProgrammingEmbeddedSystem
root. The search/graph helpers index the project root; only the routed skills
corpus stays bundle-local under `agents-workflow/skills/`.

## 1. Session start

1. Paths below are relative to `agents-workflow/` unless stated otherwise.
   Run Python helper commands from that directory. Skim `skills/ROUTER.md` and
   pick skills by their frontmatter descriptions.
2. For non-trivial or resumed work, check the project-root `agent-memory/LATEST.md`
   (generated locally; if absent, run `memory_views.py` or `repo_search.py recent`);
   when useful, pull adjacent context:
   `python maintenance/knowledge-graph/scripts/graph_query.py related "<keywords>" --hops 2`.
3. Check `knowledge-base/` before any web research - it accumulates prior findings.
4. Do not archive user messages automatically. `prompts/` is historical; add to
   it only when the user explicitly asks.

## 2. Scaling rules

| Task | Process |
|---|---|
| Tiny (typo, comment, one obvious line) | Just do it. `agent-memory` stub (`notes.md`) at most. No spec, no brainstorming. |
| Non-trivial (behavior change, multi-file, real risk) | Use `spec-workflow` when a durable contract helps; add `agent-memory` when the work must survive a resume; load a domain skill if one matches. |
| GitHub issue explicitly involved | `issue-workflow` owns capture/DoD/FSM/PR; `git-workflow` supplies Git/GitHub mechanics. |
| Local tracked task without an issue | Use a `tasks/T-YYYYMMDD-<slug>.md` file; no GitHub transition required. |
| Multiple plausible designs | `brainstorming` before implementation. |
| Uncertain technical claims (hardware, protocols, library APIs) | `deep-research`; trust order: official docs -> upstream source -> maintainers -> registries -> Q&A -> web. |
| Behavior/`specs/` changed | Add the changelog entry to the changed spec; regenerate `specs/INDEX.md`. |
| High-impact change | `code-review` self-check before delivering. |

Memory cadence: write at task start, on major pivots, and before the final
response - not after every tool call. Session dir:
`agent-memory/sessions/YYYY-MM-DD-short-task-slug/`.

## 3. Skill selection

There are no mandatory per-turn skills. Load a skill only when its description
matches the work:

| Task type | Skills |
|---|---|
| Non-trivial implementation | available domain skill + `spec-workflow`; add `agent-memory` when the work must survive a resume |
| Research-first implementation | `deep-research` + domain skill + `spec-workflow` |
| Review-only | `code-review`; add `git-workflow` only for GitHub operations |
| GitHub issue FSM | `issue-workflow` + `git-workflow` |

`prompt-archive` is retired. Do not recreate it or add a per-turn archive step.
`project-workflow` and `adr-audit` are retired; use `specs/`, `tasks/`,
`agent-memory/` and `adrs/README.md` directly.

## 4. Skills

Routed skills: `skills/<name>/SKILL.md`. Routing table: `skills/ROUTER.md`.
The tree: [`skills/TREE.md`](skills/TREE.md). Start at `software-craft` for
broad implementation work, or go directly to a branch for a specific intent.

- **Root hub:** `software-craft`
- **Branches:** `kotlin-best-practices`, `compiler-engineering`,
  `code-review`, `refactoring`
- **Specs & research:** `spec-workflow`, `brainstorming`, `deep-research`
- **Delivery:** `git-workflow`, `issue-workflow` (GitHub only)
- **Process:** `agent-memory`

Outside discovery:
- `optional/document-intelligence/` - document extraction, read explicitly.
- `maintenance/skill-forge/` - create/validate/register skills and refresh
  discovery links.
- `maintenance/knowledge-graph/` - build/query the local graph.

`knowledge-graph` and `skill-forge` are bundle infrastructure, not routed
intents. `skill_forge.py register` rebuilds the graph; `graph_query.py route` is
the executable check that every router row resolves. Use their scripts as tools;
do not route user requests to them.

### Vendor skills (external skill sets as git submodules)

The machinery for vendoring stays; no vendor is currently registered. Surface
with `git submodule update --init --recursive` then
`maintenance/skill-forge/scripts/skill_forge.py vendor link`; full detail in
[`skills/VENDOR.md`](skills/VENDOR.md). Two upstream layouts: `dir`
(`<root>/<name>/SKILL.md`, junction-surfaced, live) and `flat`
(`<root>/<name>.md`, Claude-Code files, symlink on POSIX / copy on Windows).
Vendor skills are indexed and routable like authored skills; exempt from the repo
authoring template.

Adding or changing a skill: follow [`skills/AUTHORING.md`](skills/AUTHORING.md),
then `python maintenance/skill-forge/scripts/skill_forge.py validate <name>`
and `python maintenance/skill-forge/scripts/skill_forge.py agents status`.

## 5. Task FSM Lifecycle

```
capture -> status:backlog -> (DoD ready) -> status:todo -> execute -> status:in-progress
                                     [branch + task log + spec + tests + code + PR]
                                                  -> PR review -> status:done
```

Use `issue-workflow` only when a GitHub issue is part of the task. Local
maintenance can use a task file and a branch without a GitHub issue. Branch
naming: `<type>/<area>-<issue>-<slug>` (omit `-<issue>` for local work).
Every agent-authored PR includes: `Tasks Log: tasks/T-YYYYMMDD-<slug>.md` -
`Why: ...` - `Model: <exact model id>` (use `Models: <id-1>, <id-2>` when several
agents contributed). Add `Fixes #<n>` only when a GitHub issue exists and
`Spec: R-XXX` only when a spec was written or changed. Every agent-authored issue
body carries the same model line. If the runtime exposes no identifier, write
`Model: unknown (<harness>)`; never guess.

## 6. Permission Boundaries

- **Always:** record any spec change in that spec's changelog; record durable
  decisions in memory when the work must survive a resume. Create the generated
  layer yourself when the work calls for it - `specs/`, `adrs/`, `agent-memory/`,
  `research/`, `knowledge-base/`, `tasks/` - and regenerate their local indexes
  instead of editing them. `prompts/` is historical and not part of the active
  layer.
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
python maintenance/knowledge-graph/scripts/graph_query.py related "keywords" --hops 2
python maintenance/knowledge-graph/scripts/graph_query.py route "intent"

# Research
python skills/deep-research/scripts/deep_research.py search "question" --preset general

# Routing validation (graph and skill-forge are maintenance tools)
python maintenance/knowledge-graph/scripts/graph_build.py
python maintenance/knowledge-graph/scripts/graph_query.py route "intent"

# Skill discovery (external skill sets are git submodules)
git submodule update --init --recursive
python maintenance/skill-forge/scripts/skill_forge.py vendor link
python maintenance/skill-forge/scripts/skill_forge.py agents link
python maintenance/skill-forge/scripts/skill_forge.py agents status
```

Routing smoke tests: `skills/evals/routing-smoke.md` - verify skill selection
stays correct after editing skills or descriptions.
