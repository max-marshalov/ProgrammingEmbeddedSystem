---
name: code-review
description: Reviews code changes for correctness, risk, maintainability, and test quality, and prepares own changes for review; also runs deep module/codebase audits. Use when reviewing a diff, PR, or branch, before requesting review on your own change, or when auditing unfamiliar code for latent bugs, security, or concurrency problems. Use refactoring to carry out structural changes.
license: Apache-2.0
metadata:
  kind: process
  hub: software-craft
---

# Code Review

Use as reviewer or as author before requesting review.

*Quality branch of `software-craft`* - applies its principles to existing code.

Two modes:
- **Diff review** (default, below) - a PR or working-tree change.
- **Deep audit** - whole module/codebase, mental-model reconstruction, latent
  bugs, security, tech debt. Follow [references/deep-audit.md](references/deep-audit.md).

## Review Workflow

1. **Scope the change.** Read the intent first (PR body, task log, spec `R-XXX`),
   then get the real diff - never review from the file tree or from memory:
   ```bash
   git diff --stat main...HEAD          # working branch vs base
   git diff main...HEAD                 # the diff under review
   gh pr diff <n>                       # a specific PR
   git log --oneline main...HEAD        # commit-by-commit intent
   ```
   `main...HEAD` (three dots) shows the change against the merge base, so
   unrelated commits pulled from the base branch do not pollute the review.
2. **Sort the files by risk**, not by the order the diff prints them: contract
   and schema changes, then concurrency and error paths, then everything else.
3. **Review in the order below**, recording findings as you go with severity labels.
4. **Verify, do not assume.** Run the tests or the reproduction the change claims
   to fix; if you cannot run them, say the finding is unverified.
5. **Report findings first**, then a one-paragraph summary and the merge verdict.

Large diff (over ~400 changed lines) - review by coherent group and say which
groups you did and did not read; never approve an unread diff.

## Risk Checklist (run on every diff)

- **Secrets and config**: keys, tokens, `.env`, connection strings, private hosts
  added or logged. Treat any credential in a diff as blocking.
- **Untrusted input**: values from users, files, network, or other agents reaching
  a shell, SQL, path, deserializer, or template without validation.
- **Concurrency**: shared mutable state, missing cancellation, blocking calls on a
  UI or event-loop thread, lock ordering.
- **Error paths**: swallowed exceptions, lost context, partial writes with no
  rollback, failures that leave state half-updated.
- **Data and migrations**: destructive or irreversible steps, missing backfill,
  no rollback path.
- **Dependencies**: new or bumped third-party packages - justified, pinned, and
  from a source the repo already trusts.
- **Compatibility**: public API, serialized format, or CLI contract changed
  without a version note.

## Review Order
1. Intent: read PR/task summary first.
2. Design: architecture/layer fit.
3. Correctness: logic, edge cases, contracts.
4. Risk: security, concurrency, data loss, migrations.
5. Tests: coverage of changed behavior.
6. Maintainability: complexity, naming, docs.

## Severity Labels
- `[blocking]` correctness/security/contract risk.
- `[should]` important improvement.
- `[nit]` minor non-blocking item.
- `[question]` clarification request.
- `[fyi]` informational note.

## Reviewer Guardrails
- Do not block on style when design/correctness is unresolved.
- Do not approve unread large diffs.
- Critique code, not person.
- Include rationale for non-trivial comments.

## Author Guardrails
- Self-review full diff before submission.
- Keep one logical change per PR.
- Keep CI green before review.
- Respond to each comment with fix/rationale.

## Ready-To-Merge Gate
- Behavior change is covered by tests.
- Agent-authored PR body (and linked issue body when present) states the
  model(s) used (`Model:`/`Models:`).
- No unresolved blockers.
- Docs/spec updated when behavior/contracts changed.
- Risks and rollback notes are explicit when needed.

## Output Budget
- Findings first, severity-sorted.
- Summary only after findings.
