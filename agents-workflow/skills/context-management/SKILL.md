---
name: context-management
description: Maintains durable topic knowledge under .agents/context/ topic folders - progress, decisions, findings, session log. Use when work on one topic spans several sessions, when a decision or finding must survive the current task, or when handing a topic off. Use agent-memory for per-session state and knowledge-graph to retrieve across corpora.
license: Apache-2.0
metadata:
  kind: process
---

# Context Management

Use this skill on every new task and every major scope change together with `agent-memory`.

- `agent-memory` tracks session lifecycle and retrieval (`agent-memory/sessions/...`).
- `context-management` tracks durable topic knowledge for this repo (`.agents/context/<topic>/...`).

## What Goes Here vs. In agent-memory

Both are written during the same task; they answer different questions.

| Question | File |
|---|---|
| What was I doing in *this* task, and where did I stop? | `agent-memory/sessions/.../summary.md` |
| What is true about *this topic*, across every task that touched it? | `.agents/context/<topic>/` |
| Why is the code shaped this way, permanently? | an ADR (`adr-audit`) |
| What is the *planned* change? | a spec (`spec-workflow`) |

Rule of thumb: if the next session would need it even while working on a
*different* task in the same area, it belongs here, not in session memory.

## When to Update

Update context files when any of these happen:
- A significant decision is made.
- A subtask completes.
- A new technical finding changes implementation choices.
- Scope changes or work is paused.
- The session is ending and needs a clean handoff.

## Directory Model

Store topic context under:

```text
.agents/context/<feature-or-topic>/
  progress.md
  decisions.md
  findings.md
  session-log.md
  todo.md        (optional)
```

Use one directory per topic. Keep names `kebab-case`.

## Minimal File Contracts

### progress.md
- Current status (`In Progress`, `Blocked`, `Complete`).
- Completed steps.
- In-progress step.
- Next steps.
- Blockers.
- `Context for Next Session` (2-5 sentences).

### decisions.md
For each decision:
- Date and short title.
- Decision.
- Rationale.
- Alternatives considered.
- Implications.
- Revisit conditions.

### findings.md
For each finding:
- Date.
- Finding.
- Source (file/spec/link).
- Impact on implementation.

### session-log.md
Append-only chronological entries:
- Goal.
- Accomplished.
- Key outputs.
- Unresolved items.

### todo.md (optional)
Use for multi-step execution to preserve immediate work queue.

## Resume Workflow

At resume:
1. Read `progress.md` first.
2. Skim `decisions.md` and `findings.md`.
3. Read the latest `session-log.md` entry.
4. Cross-check with `agent-memory/LATEST.md` if session context and topic context diverge.

## Graph linkage

`## `/`### ` headings in `decisions.md` and `findings.md` become `decision`/`finding` nodes in
the `knowledge-graph`, linked to their `context-topic` via `derived-from`. Reference specs
(`R-XXX`), issues (`#n`), and other topics with `[[name]]` so cross-topic edges form. Retrieve
a topic's surroundings with `graph_query.py neighbors context-topic:<topic>`.

## Guardrails

- Do not keep critical design context only in chat.
- Do not mix unrelated topics in one directory.
- Do not rewrite history in `session-log.md` (append only).
- Prefer concise facts over long narrative.
- Keep context consistent with current code/spec state.

## Output Budget

Keep updates compact and high-signal:
- `progress.md`: usually <= 40 lines.
- `decisions.md` / `findings.md`: one short section per item.
- `session-log.md`: one concise entry per session or major pivot.
