# GitHub issues: reading, creating, triage, lifecycle

## Reading an issue before working on it

1. Read the full issue and **all comments** - requirements evolve in comments.
2. Check linked PRs/commits (work may be partially done), labels, milestone.
3. Ask a clarifying question in a comment if anything is unclear.

```bash
gh issue view <n> [--comments] [--web]
```

## Creating

For an agent-authored issue, include the model(s) used in the body:
`Model: <exact model id>`, or `Models: <id-1>, <id-2>` when several agents
contributed. The `## Model` section is required for agents; humans may omit it.

**Bug report** - everything needed to reproduce without back-and-forth:

```markdown
## Description        (one sentence)
## Steps to Reproduce (numbered)
## Expected Behavior
## Actual Behavior    (errors, stack traces, screenshots - mandatory)
## Environment        (OS, runtime, version/commit)
## Model
Model: <exact model identifier>
```

**Feature request:**

```markdown
## Problem / Motivation
## Proposed Solution   (outcome-focused, not implementation-prescriptive)
## Alternatives Considered
## Acceptance Criteria (checklist)
## Model
Model: <exact model identifier>
```

```bash
gh issue create --title "fix: NPE in OrderService when cart is empty" \
  --body-file body.md --label "bug" --assignee @me
```

One issue per problem; acceptance criteria prevent scope creep.

## Labels

Type: `bug` / `feature` / `chore` / `docs`. Priority: `priority: high|low`.
State: `blocked`, `duplicate`, `wontfix`. Community: `good first issue`, `help wanted`.

```bash
gh issue edit <n> --add-label "bug,priority: high"
```

## Linking to code and PRs

- `Closes #42` / `Fixes #42` in a PR body auto-closes on merge; `Refs #42` links
  without closing.
- Reference issues in commit messages and code comments where context helps.

## Triage

1. Reproduce the bug / validate the request.
2. Label (type + priority), add to milestone/project, assign or leave open.
3. Close duplicates (`Duplicate of #37`) and stale issues with an explanation.

## Lifecycle commands

```bash
gh issue list [--label "bug"] [--assignee @me]
gh issue close <n> -c "Fixed in #89"
gh issue edit <n> --milestone "v1.5"
gh issue comment <n> --body "..."
```

Keep issues living documents: update them when scope or approach changes.
