# Agent Memory Templates

Load this only when creating a session from scratch or when a memory file shape is unclear.

## Full Session

`context.md`
```md
# Context

## Task

## Repo Facts

## Constraints

## Active Decisions

## Relevant Paths
```

`summary.md`
```md
# Summary

## Status

## Work Completed

## Current State

## Remaining Follow-Ups
```

`spec-analysis.md`
```md
# Spec Analysis

## Explicit Requirements

## Inferred Requirements

## Chosen Defaults

## Acceptance Criteria

## Out of Scope
```

`reasoning.md`
```md
# Reasoning

## Main Decisions

## Tradeoffs

## Risks

## Notes For Future Agent Runs
```

## Stub Session

Use `agent-memory/templates/session-stub/notes.md` only for tiny tasks that are complete in one short step.

Checklist:
- Full mode for coding, research, specs, debugging, or multi-file work.
- Stub mode only for tiny, obvious, low-value-to-resume tasks.
- After editing a session, run `python skills/agent-memory/scripts/memory_views.py`;
  never hand-edit `LATEST.md` or `sessions/INDEX.md`.
