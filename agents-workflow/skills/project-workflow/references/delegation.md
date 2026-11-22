# Delegating tasks to other agents

A task written for another agent is a **handoff contract**: the receiving
agent (a fresh context - no session memory) must be able to pick it up,
execute it, and self-verify completion without a human re-explaining
anything. A vague ask ("implement the export") becomes rework and drift;
an explicit brief is executed once and correctly.

This file defines the four **mandatory** pillars every delegated task must
have, and the canonical brief template. The root skill enforces it as a
non-negotiable rule; this is the detail.

## Contents
- Why written delegation
- The four mandatory pillars
- The task brief (`tasks/T-YYYYMMDD-<slug>.md`)
- Definition of Done - quality bar
- Acceptance criteria - format
- Indexability - how a task is found
- Worked example
- Boundaries vs sibling skills

## Why written delegation

Agents lose context between sessions and between each other. Research and
the agent-skills standard both point one way: a skill/task is a
self-contained folder the agent loads on demand (discovery -> activation ->
execution). The same applies to a single task - it must be loadable and
executable from its file alone. Verbal handoff, DMs, or "you know what I
mean" are not recoverable and not auditable.

A written brief also gives the three benefits the Agile Definition of Done
exists for: it guides pre-implementation thinking, limits rework once
accepted, and removes the "are you DONE-done?" ambiguity between the
delegating agent and the executor.

## The four mandatory pillars

Every task delegated to another agent MUST have all four. Reject the brief
for the receiving agent if any is missing - ask for it first (act as a
systems analyst, not a stenographer).

1. **Indexable** - a stable `T-YYYYMMDD-<slug>` ID, a task file listed by the
   generated `tasks/INDEX.md`, and cross-links to the spec (`R-XXX`) and
   affected contracts (`B-<AREA>-NNN`). A task
   with no ID and no task file is unfindable by the knowledge-graph,
   unrecoverable across sessions, and cannot be referenced from a PR.
   See "Indexability" below.
2. **Description** - goal, current-state context, scope, and explicit
   non-goals; enough that a fresh agent understands *what* and *why*
   without reading the whole codebase. Name actual files/modules.
3. **Definition of Done (DoD)** - an objective, verifiable checklist of the
   artifacts and quality gates the task must clear (process + artifact
   quality, not behavior). See quality bar below.
4. **Acceptance criteria** - behavior-level, testable pass/fail conditions
   the executor can self-check, preferably `Given/When/Then`, each mapped
   to a contract ID. See format below.

## The task brief (`tasks/T-YYYYMMDD-<slug>.md`)

Lives at `tasks/T-YYYYMMDD-<slug>.md` in the target project (same file the
project uses as the task log). One task per file. When you
delegate, fill every section before handing off:

```markdown
# T-YYYYMMDD-<slug> - <type(area): short description>

- **Status:** backlog | todo | in-progress | done
- **Spec:** R-XXX (or "new requirement" / "n/a")
- **Contracts touched:** B-<AREA>-NNN ...
- **PR:** #<n> (when open)

## Goal
<!-- One sentence: what the receiving agent must achieve and why. -->

## Context
<!-- Current state of the code: which modules/files exist now, what they do,
     the relevant mechanism (`mechanisms/<x>.md`) or screen. Be concrete. -->

## Scope
<!-- What is in this task. -->
## Non-goals
<!-- What is explicitly out of scope (avoids over-reach by the executor). -->

## Definition of Done  <!-- pillar 3: objective, verifiable checklist -->
- [ ] <artifact produced: e.g. "exports/csv.py implements write_csv()">
- [ ] <quality gate: e.g. "lint + typecheck + unit tests green">
- [ ] <process gate: e.g. "spec R-XXX updated in the same PR">
- [ ] <process gate: e.g. "task file + generated index refreshed; PROJECT.md registry updated">
- [ ] <gate: e.g. "no behavior change outside the listed contracts">

## Acceptance criteria  <!-- pillar 4: behavior-level, testable -->
<!-- Given/When/Then, each mapped to a contract. -->
- AC1 (B-EXPORT-002): **Given** a populated report, **When** the user clicks
  Export, **Then** a CSV is written to the chosen path within 1 s.
- AC2 (B-EXPORT-003): **Given** an empty report, **When** the user clicks
  Export, **Then** the button is disabled and no file is written.

## Inputs / outputs
<!-- Files produced/changed, APIs added, commands to run. -->

## Notes / links
<!-- Pointers the executor needs: related PRs, prior decisions, gotchas. -->
```

## Definition of Done - quality bar

The DoD is the **artifact and process** contract (the acceptance criteria
cover behavior). Each item must be:

- **Objective and verifiable** - a reviewer (human or agent) can answer
  yes/no from the artifact alone. Reject "done well", "handles errors",
  "clean code". Use "tests green", "file X exists", "registry updated".
- **Atomic** - one verifiable fact per checkbox; split compound items.
- **Minimum sufficient** - the smallest set that makes the increment
  genuinely done (shippable), not an aspirational wish list.
- **Spelled out, not assumed** - a DoD that is only a shared understanding
  loses its value; the checklist in the file *is* the contract.

A task is not done until every DoD box is checked AND every acceptance
criterion passes. DoD = "was it built properly"; acceptance = "is the
behavior right".

## Acceptance criteria - format

Prefer **Given/When/Then** (BDD): it is unambiguous and maps 1:1 to a test.
Each criterion links to a behavioral contract (`B-<AREA>-NNN`) so the
executor knows the observable boundary.

- **Given** the starting state/precondition.
- **When** the action/trigger occurs.
- **Then** the observable, measurable outcome (state, output, error, timing).

Quality rules (mirror the EARS quality bar in `contracts.md`): testable,
observable at a boundary, one behavior per criterion, measurable where it
matters (timeouts, limits, formats stated). If the behavior is already a
contract, link it rather than restating ("AC1: B-EXPORT-002 holds").

## Indexability - how a task is found

A delegated task must be discoverable by a fresh agent, by the
knowledge-graph, and from a PR. Three things make it so:

1. **Stable ID** `T-YYYYMMDD-<slug>` - assigned once, never reused. Referenced from the
   PR body (`Tasks Log: tasks/T-YYYYMMDD-<slug>.md`), the spec, and contracts.
2. **Task file + index entry** - the task file carries id, title, status,
   links (issue, brief file, PR, contracts); `tasks/INDEX.md` is the local
   offline-readable view. Status moves in the file mirror the issue labels.
3. **Cross-links** - the brief links to its spec (`R-XXX`) and the contracts
   it changes (`B-<AREA>-NNN`); those link back. This is what the
   knowledge-graph walks: `graph_query.py neighbors task:T-20261122-csv-export --hops 2`.

If any of the three is missing, the task is an orphan: no agent can prove
it exists, and a PR cannot tie back to it.

## Worked example

Delegating "CSV export for the reports screen" to an executor agent:

```markdown
# T-20261122-csv-export - feat(export): CSV export for reports

- **Status:** todo
- **Spec:** R-019
- **Contracts touched:** B-EXPORT-002, B-EXPORT-003
- **PR:** (pending)

## Goal
Let the user export the currently displayed report table to CSV from the
Reports screen.

## Context
`reports/table_view.py` renders the report; `reports/model.py` holds rows
as `list[ReportRow]`. No export code exists. Mechanism doc:
`mechanisms/report-rendering.md`.

## Scope
- Add `exports/csv.py` with `write_csv(rows, path)`.
- Wire an Export button into `reports/table_view.py` (see `screens/reports.md`).

## Non-goals
- Excel/PDF formats, scheduled/background export, format settings dialog.

## Definition of Done
- [ ] `exports/csv.py` exposes `write_csv(rows, path) -> None`.
- [ ] Export button wired in `reports/table_view.py` per `screens/reports.md`.
- [ ] Unit tests for `write_csv` (empty, populated, special chars) added and green.
- [ ] `lint` + `typecheck` + `pytest` green.
- [ ] Spec R-019, task file, and `PROJECT.md` registry updated in this PR; generated `tasks/INDEX.md` refreshed locally and left uncommitted.

## Acceptance criteria
- AC1 (B-EXPORT-002): **Given** a populated report, **When** the user clicks
  Export, **Then** a CSV is written to the chosen path within 1 s.
- AC2 (B-EXPORT-003): **Given** an empty report, **When** the user clicks
  Export, **Then** the button is disabled and no file is written.

## Notes / links
- EARS contracts: `contracts/export.md`.
```

## Boundaries vs sibling skills

- **`issue-workflow`** owns the FSM execution of a task (capture → backlog →
  todo → in-progress → PR → done). This file defines the content quality of the
  shared local task brief; link it from the issue rather than duplicating it.
- **`git-workflow`** owns the branch, commit, issue, and PR mechanics used by
  that FSM.
- **`spec-workflow`** owns acceptance criteria for a *planned change*
  (`R-XXX`). The brief's acceptance criteria are that spec's criteria,
  linked, not duplicated.
- **`contracts/`** (this skill) owns the current behavioral truth
  (`B-XXX`). Acceptance criteria *reference* contracts; when the task
  merges, the contract records the new truth.
