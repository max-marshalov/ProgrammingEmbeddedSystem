---
name: git-workflow
description: Manage Git and GitHub mechanics end-to-end - inspect state, stage, commit, branch, rebase, resolve conflicts, push, open pull requests, and triage issues. Use for repository delivery operations; use issue-workflow when the request is specifically capture, execute, or report in the labeled issue FSM.
compatibility: Requires git; pull-request and issue operations also require the gh CLI
license: Apache-2.0
metadata:
  kind: process
---

# Git Workflow

One skill for all git and GitHub work. This file covers the core flow; load a
reference file only when that sub-area is actually involved:

- Commit message format and atomic-commit rules: [references/commits.md](references/commits.md)
- Branch strategy, naming, rebasing: [references/branching.md](references/branching.md)
- Merge/rebase conflict resolution: [references/conflicts.md](references/conflicts.md)
- PR structure, review etiquette, merge strategies: [references/pull-requests.md](references/pull-requests.md)
- Issue anatomy, labels, triage, lifecycle: [references/issues.md](references/issues.md)

## Core flow

1. Inspect state: `git status --short --branch`, `git diff --stat`.
2. Group changes by intent, not by file type. Read only the diffs needed to
   understand each group.
3. Watch for secrets, credentials, `.env`, keys, and unrelated work.
4. Stage and commit one coherent group at a time; re-check status after each commit.
5. Push only when requested; for new branches push with upstream tracking.
6. Use `gh` for PRs, checks, and issues.
7. Agent-authored issues and PRs state the model(s) used in the body:
   `Model: <exact model id>`, or `Models: <id-1>, <id-2>` when several agents
   contributed.

## Commits (summary)

- One logical change per commit; use `git add -p` to split mixed files.
- Conventional Commits: `type(scope): summary` - imperative mood, <= 72 chars,
  types `feat|fix|refactor|test|docs|chore|perf|style|revert`.
- Body explains *why*; footer links issues (`Closes #42`) and breaking changes.

## Branches (summary)

- Branch from an up-to-date base: `git switch main && git pull --rebase && git switch -c <name>`.
- Naming: `<type>/<issue-id>-<short-description>`, lowercase, hyphens.
- Keep branches short-lived; rebase onto the base regularly; delete after merge.

## Pull requests (summary)

- Before opening: rebase onto base, self-review `git diff origin/main...HEAD`,
  make sure build and tests pass.
- Title follows Conventional Commits; body answers *what changed, why, how to verify*
  and links the issue (`Closes #<id>`).
- Target <= 400 changed lines per PR; split larger work.

## Guardrails

- Never hard reset, discard, force-push, or amend pushed history unless explicitly requested.
- Never force-push to `main`/`master` or any shared branch; `--force-with-lease`
  only on your own feature branch after deliberate rebasing.
- Never commit unresolved conflict markers, secrets, or commented-out code.
- Never merge with failing CI.
- If push fails, report whether it is auth, non-fast-forward, or remote policy.

## Output budget

- Commit plan: 3-6 bullets max.
- Final report: commit SHAs, push/PR result, intentionally excluded files, residual risks.
