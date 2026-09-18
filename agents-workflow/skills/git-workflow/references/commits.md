# Commits: atomic changes and Conventional Commits

## Before committing

- Review every changed file with `git status` and `git diff` before staging.
- Verify no unintended files (generated output, IDE configs, secrets, build artifacts);
  keep `.gitignore` current.
- Run build and tests locally - do not commit broken code.

## Atomic commits

- Each commit is one logical change a reviewer can understand in isolation.
- Do not bundle refactoring with feature work, or unrelated fixes together.
- Use `git add -p` to stage only the relevant hunks from a mixed file.
- Prefer many small commits over one large one - easier to review, bisect, revert.

## Message format

```
<type>(<scope>): <short summary>

[optional body]

[optional footer(s)]
```

| Type | When |
|------|------|
| `feat` | New user/consumer-visible functionality |
| `fix` | Bug fix |
| `refactor` | Neither fixes a bug nor adds a feature |
| `test` | Adding or fixing tests |
| `docs` | Documentation only |
| `chore` | Build, CI, dependencies, tooling |
| `perf` | Performance improvement |
| `style` | Formatting only, no logic change |
| `revert` | Reverting a previous commit |

Summary line: imperative mood ("add", not "added"), <= 72 chars, no trailing period,
specific ("fix NPE in UserService when email is null", not "fix bug").

Body (optional): explain *why*, not *what* - the diff shows what. Wrap at 72 chars.

Footer (optional): `Closes #42` / `Fixes #17` / `Refs #8`;
`BREAKING CHANGE: <description>` when applicable.

Example:

```
feat(auth): add JWT refresh token rotation

Tokens are rotated on each refresh to limit the window of token theft.
Old refresh tokens are invalidated immediately after use.

Closes #134
```

## Pushing and history

- `git pull --rebase` before pushing; double-check remote and branch.
- Amend (`git commit --amend`) only commits not yet pushed.
- Clean up local WIP commits with `git rebase -i` before opening a PR;
  never rewrite history on shared branches.
- Never commit secrets; if one slips in, rotate it immediately and rewrite history.
