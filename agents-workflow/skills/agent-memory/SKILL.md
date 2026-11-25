---
name: agent-memory
description: Persists task context and resume notes under agent-memory/sessions/. Use when starting, pivoting in, or finishing any repository task, when resuming earlier work, and for durable topic knowledge that outlives a single session; supports full sessions and tiny-task stubs.
compatibility: Requires Python 3.11+ (standard library only)
license: Apache-2.0
metadata:
  kind: process
---

# Agent Memory

Use this skill on every task.

## Workflow
1. Create or resume `agent-memory/sessions/YYYY-MM-DD-short-task-slug/`.
2. Choose mode:
   - **Full** for non-trivial work, research, specs, implementation, debugging, or multi-step git work.
   - **Stub** only for tiny one-step tasks with no lasting design value.
3. Full mode keeps these files current: `context.md`, `summary.md`, `spec-analysis.md`, `reasoning.md`.
4. Stub mode uses one `notes.md` with `Task`, `Decisions`, and `Outcome`.
5. After editing a session, run `python skills/agent-memory/scripts/memory_views.py`; never hand-edit the generated views.
6. Refresh memory before the final user response.

## File Purposes
- `context.md`: objective, repo facts, constraints, active decisions, paths.
- `summary.md`: progress, outputs, current state, final outcome.
- `spec-analysis.md`: requirements, chosen defaults, acceptance criteria, non-goals.
- `reasoning.md`: concise tradeoffs, rejected options, risks, future notes.
- `notes.md`: tiny-task stub combining task, decisions, and outcome.

## Update Cadence
- Write at task start after initial inspection.
- Update after a major decision, user requirement change, or implementation pivot.
- Do not rewrite memory after every small read/tool call.
- Final update must match the actual end state.

## Graph linkage
- Make sessions graph-navigable: in `context.md`/`summary.md` cite `Spec: R-XXX`, `Fixes #n`,
  and `tasks/T-YYYYMMDD-<slug>.md` (legacy `tasks/T-<n>.md`) explicitly, and use `[[name]]` wikilinks to related sessions/specs/skills.
  These become typed edges in the bundle graph, so a spec/session/task link stays
  navigable after the fact.

## Retrieval
Use the cheapest tool that answers the question, in this order:
- **Native search first** for keyword lookup: grep/ripgrep and file globbing over
  `agent-memory/`, `specs/`, `knowledge-base/` handle any language and phrasing
  (the scripted index is English-only and stopword-limited).
- **Recency**: `python skills/agent-memory/scripts/repo_search.py recent --corpus all --top 8`
  when you need a ranked "what happened lately" list, not a keyword match.
- **Typed adjacency** (things *related to* a spec/session/issue, not textually
  similar): `python maintenance/knowledge-graph/scripts/graph_query.py related "keywords" --hops 2`
  or `neighbors session:<name>`.
- Read only the most relevant returned files.
- Use `LATEST.md` directly only when the user clearly means the most recent task.

## References
- Session templates: `skills/agent-memory/references/templates.md`.
- Full retrieval catalog: `skills/agent-memory/references/retrieval.md`.
- Stub template: `agent-memory/templates/session-stub/notes.md`.

## Retention

Session directories accumulate; an index nobody can read is not memory.

- Keep every session's `summary.md`. It is the unit other sessions retrieve.
- After a session is finished and its outcome is recorded in `summary.md` (and
  reflected in the generated `INDEX.md` after running `memory_views.py`), the
  working files (`context.md`, `spec-analysis.md`, `reasoning.md`) are only worth
  keeping while their decisions are still live. Fold anything durable into
  `adrs/` (a decision that outlives the task) or into a topic section of a new
  session's `context.md`, and say so in `summary.md` rather than leaving it
  stranded in a dated folder.
- Never delete a session that a spec, issue, or PR still links to - those links
  are what make the history recoverable.
- One task, one session directory. Resuming appends to the existing one; it does
  not create a second dated folder for the same task.

## Guardrails
- Do not keep durable facts only in chat.
- Do not mix spec interpretation with implementation summary.
- Do not dump private data, secrets, tokens, or raw chain-of-thought.
- Mark assumptions clearly.
- Prefer concrete bullets over narrative.
- If a task is non-trivial, do not use stub mode.

## Output Budget
- Memory updates should be terse: target <= 40 lines per full-mode file.
- Final response should mention only important memory implications, not every note written.
