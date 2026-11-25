---
name: issue-workflow
description: Run the GitHub issue FSM - capture a task into status:backlog with a Definition of Done, autonomously execute a status:todo issue through branch, task log, code, and PR, and report or show project status by FSM labels. Use when the user says capture/execute/report, asks to create a task, starts work on an issue, or requests project status from issue labels.
compatibility: Requires git, the gh CLI, and a GitHub repository using status:* labels
license: Apache-2.0
metadata:
  kind: process
---

# Issue Workflow (FSM)

```
capture -> status:backlog -> (DoD ready) -> status:todo -> execute -> status:in-progress
                                                       [branch + task log + spec + tests + code + PR]
                                                                    -> PR review -> status:done
```

## Preconditions (check once per session, before the first transition)

```bash
gh auth status                       # authenticated?
git remote -v                        # is there a GitHub remote?
gh label list --limit 100 | grep '^status:'   # do the FSM labels exist?
```

Create missing labels before the first transition - a transition that silently
fails leaves the FSM lying about the real state:

```bash
for s in backlog todo in-progress done; do
  gh label create "status:$s" --color ededed --force
done
```

If `gh` is missing, unauthenticated, or the repo has no GitHub remote, switch to
the local fallback below instead of guessing.

## Local fallback (no GitHub available)

The FSM is the point; GitHub is only one way to store it. Keep the same states
and the same artifacts in the project's task files and generated
`tasks/INDEX.md` (`agents-workflow/maintenance/scripts/task_index.py`):

| GitHub artifact | Local equivalent |
|---|---|
| Issue + `status:*` label | task-file header with a `Status` field |
| Issue body (Goal/Acceptance/Spec/Notes/Model) | `tasks/T-YYYYMMDD-<slug>.md` header |
| Branch `Fixes #<n>` | branch `<type>/<area>-<n>-<slug>`, `Refs T-YYYYMMDD-<slug>` in the commit trailer |
| PR body | final commit body with the same five fields (Fixes, Spec, Tasks Log, Why, Model) |

Say explicitly in the final report that the run used the local fallback and what
would have to be replayed against GitHub later.

## Capture (user says "capture" / "create a task")

Act as a systems analyst, not a stenographer: if the request lacks specifics,
ask for **Acceptance Criteria** (DoD) and which system behavior changes (**Spec**).

1. Normalize the title: `type(area): description` (`feat|fix|spec|chore|docs|idea`).
2. Create the issue in backlog:
   ```bash
   gh issue create --title "<title>" --body "<body>" --label "status:backlog"
   ```
   Body sections: **Goal**, **Acceptance** (DoD checklist), **Spec** (`R-XXX` if
   applicable), **Notes**, **Model** (`Model: <exact model id>`, or
   `Models: <id-1>, <id-2>` when several agents contributed).
3. Do not open a PR at this stage. If the DoD is already clear, offer to move
   the issue to `status:todo`.

## Execute (issue is in `status:todo`)

1. **FSM transition.** Check for an existing PR/branch first:
   ```bash
   gh pr list --search "Fixes #<n>" --state open --json number,headRefName
   ```
   Reuse the existing branch if found; otherwise `git switch -c "<type>/<area>-<n>-<slug>"` from `main`.
   ```bash
   gh issue edit <n> --remove-label "status:todo" --add-label "status:in-progress"
   ```
2. **Task log** `tasks/T-YYYYMMDD-<slug>.md` (committed in the same PR): **Why**, **Goal**,
   **Plan** (3-7 checkboxes incl. tests), **Acceptance** (link to issue DoD),
   **Model** (`Model: <exact model id>` or `Models: <id-1>, <id-2>`).
3. **Spec.** If behavior changes, update the spec rules (`R-XXX`) via `spec-workflow`.
4. **Implement test-first:** failing test -> code -> build/lint/test green.
5. **PR.** Body must contain:
   ```
   Fixes #<n>
   Spec: R-XXX (or "New requirement" / "n/a")
   Tasks Log: tasks/T-YYYYMMDD-<slug>.md
   Why: <motivation>
   Model: <exact model id>
   ```
   Use `Models: <id-1>, <id-2>` when several agents contributed; append new
   identifiers instead of replacing existing ones.
   One PR per issue: log + spec + tests + code. On "Request Changes", fix code
   and task log in the same PR.

## Report (user says "report" / "show status")

1. Group issues by label: `status:backlog` / `status:todo` / `status:in-progress` / `status:done`.
2. Identify blockers:
   - `in-progress` issues without an open PR;
   - PRs with Request Changes (agent must react);
   - PRs awaiting merge (human must react).
3. Output: short per-column summary + blocker list + top priority next action.

## Guardrails

- Never skip the FSM label transitions - they are the observable state.
- One issue per problem; one PR per issue.
- Every commit and PR carries `Why: ...`.
- Every agent-authored issue and PR body carries `Model:` or `Models:`; never
  open or update one without it.
