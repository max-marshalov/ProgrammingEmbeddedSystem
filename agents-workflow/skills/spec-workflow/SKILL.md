---
name: spec-workflow
description: Writes, reviews, and indexes implementation specs. Use when starting non-trivial coding (features, refactors, architecture, APIs, multi-file changes), when reviewing a spec or design doc for readiness, or when files under specs/ change and specs/spec.md must be updated.
license: Apache-2.0
metadata:
  kind: process
---

# Spec Workflow

Covers the full spec lifecycle: write -> review -> keep the index current.
Thresholds for what counts as non-trivial: [references/non-trivial.md](references/non-trivial.md).

## Writing a spec

1. Restate the task in concrete engineering terms; inspect relevant repo context first.
2. Choose full spec or stub; write/update `specs/YYYY-MM-DD-short-task-slug.md`
   (or extend an existing spec when it is clearly the right home).
3. Implement only after the spec reflects the current plan; if implementation
   materially diverges, update the spec before continuing.
4. Verify the result against the spec's acceptance criteria.

**Full spec contents:** problem statement, goals, non-goals, repo context and
affected files, constraints/assumptions, proposed approach, alternatives
considered, risks, verification plan, acceptance criteria.

**Stub spec** (tiny obvious changes only): intent, affected file, planned
change, acceptance criteria - one screen max.

Templates: `specs/templates/implementation-spec.md`, `specs/templates/spec-stub.md`.

## Reviewing a spec

Priority order: correctness/feasibility -> scope clarity (goals/non-goals) ->
risks and failure modes -> verification and acceptance criteria -> wording.

Checklist:
- Problem statement explicit; goals measurable; non-goals explicit.
- Approach references actual modules/files; alternatives listed briefly.
- Risks include mitigation; verification plan is executable; criteria testable.
- Failure modes, rollback, observability, security/privacy covered where relevant.
- Would two engineers build the same thing from this doc?

Feedback labels: `[blocking]` / `[should]` / `[nit]` / `[question]`.
Resolve blockers in the doc text, not only in comments. Do not approve a spec
with vague acceptance criteria; do not block on style before logic is sound.

## Keeping the index current

**Rule: if any `specs/*.md` changed, update `specs/spec.md` in the same commit.**

1. Update one index row per changed spec file (title = spec H1, concise description).
2. Add a dated changelog entry with a label: `created` / `updated` / `superseded` /
   `removed`. Name specific sections/behaviors, no generic wording.
3. Verify links resolve.

Cross-check for drift: `python skills/knowledge-graph/scripts/graph_build.py --emit-spec-index`
prints a generated index block (it does not write `spec.md`; the changelog stays hand-written).

## Guardrails

- Do not write vague specs that only restate the request; name actual files,
  modules, and subsystems.
- Keep facts, assumptions, goals, and implementation details separate.
- Make acceptance criteria testable.
- Record rejected alternatives briefly when they influenced the plan.
- Never split a spec change and its `spec.md` update across commits.

## Output budget

- Full specs as short as the risk allows; stubs fit on one screen.
- Review findings: 3-10 bullets, severity-first.
- Do not duplicate long brainstorming output; summarize the winning rationale.
