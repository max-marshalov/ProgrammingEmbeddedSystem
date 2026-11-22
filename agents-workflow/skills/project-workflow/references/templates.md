# Project documentation templates

## Contents
- PROJECT.md (brief + registry)
- TASKS.md (task policy; generated tasks/INDEX.md is the table)
- Task brief - delegated task: see [delegation.md](delegation.md)
- Screen file + SCREENS.md index
- Mechanism file
- Contract file: see [contracts.md](contracts.md)

## PROJECT.md

```markdown
# <Project name>

## Brief
- **What:** one paragraph - what the product is.
- **For whom:** primary users / consumers.
- **Why:** the problem it solves; what "done well" looks like.
- **Stack:** languages, frameworks, platforms (link PROJECT_GRAPH.md for detail).
- **Constraints:** non-negotiables (offline-first, latency budget, OS support...).

## Document registry
<!-- One row per doc under project/. Update in the SAME commit as the doc. -->
| Document | Purpose | Updated |
|---|---|---|
| [TASKS.md](TASKS.md) | Task registry | YYYY-MM-DD |
| [contracts/auth.md](contracts/auth.md) | Auth behavioral contracts | YYYY-MM-DD |
| [screens/SCREENS.md](screens/SCREENS.md) | Screen catalog index | YYYY-MM-DD |
| [mechanisms/sync-engine.md](mechanisms/sync-engine.md) | Offline sync logic | YYYY-MM-DD |

## Changelog
<!-- Dated entries for registry-level events: doc created/superseded/removed. -->
```

## TASKS.md

`TASKS.md` is a tracked policy page, not a shared table. Task files live at
`tasks/T-YYYYMMDD-<slug>.md`; `tasks/INDEX.md` is generated locally and never
committed.

```markdown
# Task registry

Task files live in `tasks/`. The local index `tasks/INDEX.md` is generated;
never edit or commit it.

## IDs
- New task: `T-YYYYMMDD-<slug>`.
- Legacy numeric IDs are frozen.
```

Rules: every non-trivial task gets a task file when captured; status changes
live in that file; link affected spec, contract, and ADR IDs. Rebuild the index
with `python skills/project-workflow/scripts/task_index.py` (from `agents-workflow/`); do not edit it.

## Task brief (`tasks/T-YYYYMMDD-<slug>.md`) - delegated task

A task handed to another agent MUST have all four pillars: indexable,
description, Definition of Done, and acceptance criteria. Full template,
quality bars, and a worked example: [delegation.md](delegation.md).

```markdown
# T-YYYYMMDD-<slug> - <type(area): short description>
- **Status:** todo | in-progress | done
- **Spec:** R-XXX | Contracts: B-<AREA>-NNN | PR: #<n>
## Goal          <!-- one sentence: what + why -->
## Context       <!-- current state: which files/modules exist now -->
## Scope / Non-goals
## Definition of Done   <!-- pillar 3: objective, verifiable checklist -->
## Acceptance criteria  <!-- pillar 4: Given/When/Then, mapped to contracts -->
## Notes / links
```

## Screen file (`screens/<screen-slug>.md`)

```markdown
# Screen: <Name>

- **Purpose:** what the user accomplishes here (one sentence).
- **Route/entry:** how the user gets here (menu path, deep link, hotkey).

## Layout
<!-- Zones, not pixels. ASCII sketch encouraged for desktop apps. -->
| Zone | Contents |
|---|---|
| Header | title, search field, settings button |
| Main | results table (columns: ...) |
| Footer | status bar, sync indicator |

## States
| State | When | Shown |
|---|---|---|
| Empty | no data yet | onboarding hint + CTA |
| Loading | fetch in progress | skeleton/spinner |
| Error | fetch failed | error banner B-NET-004 + retry |
| Populated | data present | main table |

## Actions
<!-- Every user action maps to a behavioral contract. -->
| Action | Trigger | Behavior (contract) |
|---|---|---|
| Search | typing in search field | B-SEARCH-001 |
| Export | Export button | B-EXPORT-002 |

## Navigation
- From: <screens/entry points leading here>
- To: <screens reachable from here + what triggers each transition>
```

`screens/SCREENS.md` is the index: one row per screen (name, purpose, file
link) plus a navigation map (list or Graphviz diagram rendered with `dot`).

## Mechanism file (`mechanisms/<mechanism-slug>.md`)

```markdown
# Mechanism: <Name>

- **Purpose:** what this subsystem is responsible for.
- **Entry points:** public API / handlers / jobs that invoke it (file:symbol).

## How it works
<!-- Data flow from input to effect. Steps or a small diagram.
     Aim for "what a new engineer must know before touching this". -->

## Invariants
<!-- What must always hold; what breaks if violated. -->

## Failure modes
<!-- Known error paths, retries, timeouts, degraded behavior. -->

## Related
- Contracts: B-XXX-NNN...
- Screens: <screens surfacing this mechanism>
- Specs/ADRs: R-XXX, adrs/ADR-YYYYMMDD-<slug>
```
