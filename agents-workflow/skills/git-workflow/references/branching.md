# Branching: strategy, naming, upkeep

## Strategy

Default to trunk-based development: one permanent `main`, short-lived feature
branches (<= 2 days of work) merged via PR, feature flags for incomplete work.

Use Git Flow only for versioned-release projects:
`main` (production) / `develop` (integration) / `feature/*` / `release/*` / `hotfix/*`.

## Naming

Format: `<type>/<issue-id>-<short-description>`

```
feature/142-user-avatar-upload
fix/87-null-pointer-on-login
chore/update-spring-boot-3.2
hotfix/219-payment-gateway-timeout
```

Lowercase and hyphens only; include the issue ID when one exists; keep the
description 3-5 words. Avoid generic names (`fix`, `wip`, `my-branch`).

## Creating

```bash
git switch main && git pull --rebase   # base must be up to date
git switch -c feature/142-user-avatar-upload
```

Branch from `main` (trunk-based) or `develop` (Git Flow), not from another
feature branch unless deliberately stacking. Prefer `git switch -c` over
`git checkout -b`.

## Keeping up to date

```bash
git fetch origin && git rebase origin/main
```

- Rebase feature branches regularly to keep history linear and conflicts small.
- Coordinate before rebasing a branch shared with others (rebase rewrites history).
- Stash or commit WIP before switching: `git stash push -m "wip: <what>"`.

## Cleanup

- Delete branches after merge: `git branch -d <name>`,
  `git push origin --delete <name>`; prune with `git fetch --prune`.
- Never commit directly to `main`/`develop` - always via PR.
- Close and delete abandoned branches instead of leaving them open.

## Navigating

```bash
git branch -av                    # all branches with last commit
git log --oneline --graph --all   # visualize the branch graph
git switch -                      # back to previous branch
```
