---
name: project-workflow
description: "Maintain a project's living documentation and navigate its code. Two modes - Orient: scan a codebase into a typed navigation graph (PROJECT_GRAPH.md); Steward: keep the project documentation layer current - project brief and document registry, behavioral contracts (EARS), desktop/UI screen catalog, mechanism/logic docs, the task registry, and task briefs delegated to other agents (each indexable with a Description, Definition of Done, and acceptance criteria). Use when onboarding to an unfamiliar codebase, when app behavior, screens, or logic must be described, when delegating a task to another agent, or when the project's docs and task lists need creating or updating; use issue-workflow to execute the issue FSM."
compatibility: Requires Python 3.11+ (standard library only)
license: Apache-2.0
metadata:
  kind: discipline
---

# Project Workflow

Root hub for application work. Owns the **project documentation layer** of the
target project and the **navigation graph** of its code, and routes to the
discipline hubs/skills that do the specialized work. Complements, never
duplicates: `spec-workflow` (change plans), `issue-workflow` (execution FSM),
`git-workflow` (Git/GitHub mechanics),
`adr-audit` (decision records), `agent-memory` (session state).

Templates for every file below: [references/templates.md](references/templates.md).
Writing behavioral contracts (EARS): [references/contracts.md](references/contracts.md).

## Discipline branches

Whole-app work fans out to these; see [`skills/TREE.md`](../TREE.md) for the full map.

| For | Go to |
|---|---|
| Kotlin implementation | `software-craft` + `kotlin-best-practices` |
| Compiler/interpreter implementation | `software-craft` + `compiler-engineering` |
| Other language/platform implementation | `software-craft` + `deep-research`; `skill-forge` for missing specializations |
| Quality | `code-review` (incl. deep audit), `refactoring` |
| Change plan / decisions | `spec-workflow`, `adr-audit`, `brainstorming`, `deep-research` |
| Delivery | `issue-workflow`, `git-workflow` |

This skill records *what the system is and does* (contracts, screens,
mechanisms, registries); the branch skills decide *how to build each part*.

## Mode 1 - Orient: scan the codebase

Build a structured navigation map when onboarding or after large structural changes.

```bash
python skills/project-workflow/scripts/project_scan.py [TARGET_DIR]   # scan
python skills/project-workflow/scripts/project_scan.py --merge-kg    # + into knowledge-graph
python skills/project-workflow/scripts/project_scan.py --dot-only    # fast .dot refresh
```

Outputs: `PROJECT_GRAPH.md` (entry points, modules, build targets, CI, configs,
deps) and `project-graph.dot`. Detects Java/Gradle/Maven, Python, C/C++/CMake,
Node.js, Go, Rust, CI configs. Extraction is heuristic (regex) - a navigation
aid, not build-system analysis. After `--merge-kg` the structure is queryable:
`graph_query.py neighbors project:<name> --hops 2`.

## Mode 2 - Steward: the documentation layer

Structure in the target project:

```
project/
  PROJECT.md      - brief (what/why/for whom) + REGISTRY of all docs below
  TASKS.md        - task policy and ordering; generated tasks/INDEX.md holds the table
  contracts/      - behavioral contracts (EARS), one file per area, IDs B-<AREA>-NNN
  screens/        - UI catalog: SCREENS.md index + one file per screen
  mechanisms/     - one doc per mechanism/subsystem: how the logic actually works
```

**What goes where:**
- **Contract** (`contracts/`): externally observable behavior - "WHEN X, THE
  SYSTEM SHALL Y". The current truth about what the system does. Testable,
  numbered, linked to implementing code and covering tests.
- **Screen** (`screens/`): one desktop/UI screen - purpose, layout zones,
  states (empty/loading/error/populated), user actions mapped to contract IDs,
  navigation to/from other screens.
- **Mechanism** (`mechanisms/`): internal logic - data flow, invariants,
  algorithms, failure modes, entry points. What a new engineer must read
  before touching that subsystem.
- **Task** (`tasks/T-YYYYMMDD-<slug>.md` + generated `tasks/INDEX.md`): id, title, FSM status, links
  to issue / brief / PR / affected contracts. A task delegated to another
  agent must meet the four pillars above (indexable, described, DoD,
  acceptance criteria) - see references/delegation.md.

## Delegating tasks to other agents (non-negotiable)

When you write a task for another agent to execute, the brief is a **handoff
contract**: a fresh context must pick it up and self-verify without a human
re-explaining. Every delegated task MUST have all four pillars - reject the
brief for the receiver and ask for the missing one first:

1. **Indexable** - stable `T-YYYYMMDD-<slug>` ID + a task file listed by the generated
   `tasks/INDEX.md` + cross-links to the
   spec (`R-XXX`) and affected contracts (`B-<AREA>-NNN`). No orphan tasks.
2. **Description** - goal, current-state context, scope, and explicit
   non-goals; name actual files/modules, not abstractions.
3. **Definition of Done** - objective, verifiable checklist of artifacts and
   quality gates (built properly). Reject "done well"; use "tests green".
4. **Acceptance criteria** - testable, behavior-level pass/fail conditions,
   preferably `Given/When/Then`, each mapped to a contract ID (behavior right).

The brief lives at `tasks/T-YYYYMMDD-<slug>.md` (the same file the `issue-workflow` FSM uses;
one task, one file, do not fork it). DoD = artifact/process contract;
acceptance = behavior contract. A task is done only when **every DoD box is
checked AND every acceptance criterion passes**.

Full template, DoD/acceptance quality bars, indexing rules, and a worked
example: [references/delegation.md](references/delegation.md).

## Registry rule (non-negotiable)

**Any change to files under `project/` updates the `PROJECT.md` registry in the
same commit** - one row per document (path, one-line purpose, last-updated
date). Same discipline as the per-spec changelog: a registry that lags is worse
than no registry.

## Update triggers

| Event | Update |
|---|---|
| Behavior changed or added | Contract file + registry; new behavior gets a new `B-` ID |
| UI screen added/changed | Screen file + `SCREENS.md` index |
| Subsystem logic changed | Its `mechanisms/` doc |
| Task captured / status moved (FSM) | task file status - mirror the `issue-workflow` labels; regenerate `tasks/INDEX.md` |
| Task delegated to another agent | `tasks/T-YYYYMMDD-<slug>.md` brief with all four pillars |
| Large structural change | Re-run the scan (Mode 1) |

## Onboarding a project (first session)

1. Run the scan; read `PROJECT_GRAPH.md`.
2. Seed `project/PROJECT.md` from the template: brief + empty registry.
3. Create `TASKS.md`; import open issues if the project uses the FSM.
4. Do **not** mass-document upfront. Fill contracts/screens/mechanisms
   incrementally - document each area the first time you touch it
   ("document-as-you-touch").

## Guardrails

- Contracts state the current truth; specs (`spec-workflow`) state planned
  change. When an implemented spec changes behavior, update the contract in
  the same PR.
- One file per screen and per mechanism - no monolithic "design.md".
- Write contracts in EARS form; reject vague ones ("should work correctly").
- Task files and the generated `tasks/INDEX.md` complement the GitHub FSM
  (`issue-workflow`), they do not replace it - the index is offline-readable.
- Outputs of the scan are point-in-time snapshots; keep generated `.dot` out
  of the target repo's history (gitignore or docs dir).
