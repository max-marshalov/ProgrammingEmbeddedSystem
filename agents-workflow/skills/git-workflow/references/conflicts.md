# Conflicts: resolving merges and rebases

## Markers

```
<<<<<<< HEAD          <- your current branch version
...
=======               <- separator
...
>>>>>>> <ref>         <- incoming version
```

During a **rebase** the sides are swapped: `HEAD` is the base you rebase onto,
`<ref>` is your own commit.

## Process

1. **Understand both sides before resolving.** Read both versions and their
   intent; `git log --merge --oneline` shows the commits involved. Never
   mechanically pick a side.
2. **Choose a strategy per file:**
   - Changes in different parts -> combine both.
   - One side refactored, other added a feature -> apply feature onto refactored version.
   - One side clearly obsolete -> keep the other.
   - Cannot tell -> do not guess; ask the author.
3. **Resolve.** For non-trivial conflicts use a 3-way merge tool (`git mergetool`,
   IDE merge view, `git diff --conflict=diff3` to see the ancestor). For simple
   ones edit directly and remove all markers.
4. **Verify: build and run tests.** A marker-free file can still be logically wrong.
   Review with `git diff --staged`.
5. **Complete:** `git add <file>` then `git commit` (merge) or
   `git rebase --continue` (rebase). Abort with `git merge --abort` / `git rebase --abort`.

## Rebase vs merge conflicts

Rebase replays commits one at a time - the same logical conflict may reappear
per commit; consider squashing local commits first (`git rebase -i origin/main`).
Merge surfaces all conflicts at once in a single merge commit.

## Prevention

- Rebase long-lived branches onto base daily; keep branches short-lived.
- Coordinate when two people touch the same files.
- Do repo-wide renames/reformats on a dedicated branch, merged before other work.
- Enable reuse of recorded resolutions: `git config --global rerere.enabled true`.

## Useful commands

```bash
git status                        # conflicted files
git diff --conflict=diff3         # 3-way diff including ancestor
git checkout --ours   -- <file>   # take your version entirely
git checkout --theirs -- <file>   # take incoming version entirely
```

Never commit unresolved markers (`grep -rn "<<<<<<<" .` catches them);
never blindly accept ours/theirs; if in doubt, abort and ask.
