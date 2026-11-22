---
name: spec-workflow
description: Use when starting non-trivial coding, reviewing an implementation
  spec, regenerating specs/INDEX.md, or deciding whether a language extension
  should be proposed and reviewed.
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

**Rule: if any `specs/*.md` changed, add a dated changelog entry to that spec in
the same commit.**

1. Add a dated entry under the changed spec's `## Changelog` (create the
   section if absent) with a label: `created` / `updated` / `superseded` /
   `removed`. Name specific sections/behaviors, no generic wording.
2. Regenerate the local catalogue:
   `python skills/spec-workflow/scripts/spec_index.py`.
3. Verify the generated links resolve. `specs/INDEX.md` is gitignored; never
   hand-edit or commit it.

`specs/spec.md` is policy. Historical entries are frozen in
`specs/CHANGELOG.md`; do not append to either shared page.

## Language extensions

Extensions are a significant step, not the default way to solve a task.
Prefer the existing language and `docs/language_spec.md`.

If you believe the language needs additional capabilities, tell the user
explicitly and propose an extension. Do not add one silently.

A proposal lives in `specs/extensions/EXT-<TOPIC>-<n>.md`, is marked
`proposed`, and is listed in `specs/extensions/README.md`. Copy
`references/language-extension-template.md`; it is the canonical header.

The user reviews the proposal and must explicitly approve it before
implementation. Silence is not approval. The agent must not self-approve.

`docs/` is human-authored: never edit it. Only the user may move an approved
extension into `docs/language_spec.md`.

Do not add new language-extension proposals or normative contracts to
`compiler/`; link to the extension or its `R-*` implementation spec. Existing
compiler README prose is a guide, not the normative source.

See `references/language-extensions.md` for the full process.

## Guardrails

- Do not write vague specs that only restate the request; name actual files,
  modules, and subsystems.
- Keep facts, assumptions, goals, and implementation details separate.
- Make acceptance criteria testable.
- Record rejected alternatives briefly when they influenced the plan.
- Never split a spec change and its changelog entry across commits.

## Output budget

- Full specs as short as the risk allows; stubs fit on one screen.
- Review findings: 3-10 bullets, severity-first.
- Do not duplicate long brainstorming output; summarize the winning rationale.
