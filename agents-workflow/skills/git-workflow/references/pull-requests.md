# Pull requests: creation, review, merging

## Before opening

- Rebase onto the latest base: `git fetch origin && git rebase origin/main`.
- Self-review `git diff origin/main...HEAD`; remove debug code, stray TODOs,
  accidental whitespace changes.
- Build and tests must pass locally; branch name and base must be correct.
- Agent-authored PRs include the model(s) used in the body: `Model: <exact
  model id>`, or `Models: <id-1>, <id-2>` when several agents contributed.

## Creating

```bash
gh pr create --title "feat(auth): add JWT refresh token rotation" \
  --base main --assignee @me --label "feature"
```

Use `--draft` for early feedback; `gh pr ready` when complete.

**Title:** Conventional Commits format, <= 72 chars, imperative, specific.

**Body** answers *what changed, why, how to verify*:

```markdown
## Summary
## Changes
## How to Test
## Screenshots (if UI change)
## Related Issues
Closes #42
## Model
Model: <exact model identifier>
```

Use Models: <id-1>, <id-2> when several agents contributed; keep earlier entries when updating the body.

**Size:** reviewable in <= 30 minutes, typically under 400 changed lines.
Split larger work into a PR sequence; keep refactoring commits separate from
feature commits within a PR.

## Reviewing

- Read the linked issue first; check out locally for non-trivial changes
  (`gh pr checkout <n>`).
- Comment on specific lines; label feedback: **must fix** (blocks merge) /
  **should fix** / **nit**.
- Approve only when genuinely satisfied; never rubber-stamp.
- `gh pr review <n> --approve | --request-changes | --comment`

## Addressing feedback

- Respond to every comment: fix, explain disagreement, or ask.
- Push new commits during active review - do not force-push (it invalidates
  review threads). Re-request review when done.

## Merging

| Strategy | When |
|----------|------|
| Squash and merge | Many WIP commits -> one clean commit on main |
| Rebase and merge | Already clean atomic commits -> linear history |
| Merge commit | Preserve full branch history (long-lived release branches) |

- CI must be green; delete the source branch after merge.
- Do not merge your own PR without approval unless sole contributor.
- Communicate on blocked PRs; close abandoned ones.

## Useful commands

```bash
gh pr list / status / view <n> / diff <n> / checkout <n>
gh pr merge <n> --squash
gh pr close <n>
```
