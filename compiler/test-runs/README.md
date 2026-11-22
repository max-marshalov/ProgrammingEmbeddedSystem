# Test runs

One Markdown file per run. The filename is `YYYY-MM-DD-<slug>.md`; keep the
metadata block at the top so the local index can sort and filter runs:

```markdown
# 271 passed on main

- **Date:** 2026-11-16
- **Command:** `./mvnw -ntp clean verify`
- **Environment:** OpenJDK 17.0.21, LLVM 23.1.5, QEMU 11.1.3, Ubuntu 22.04
- **Result:** 271 passed, 0 failures, 0 errors, 0 skipped
- **Status:** passed
```

`Status` is one of `passed`, `failed`, `observed`. Put the raw log in the body.
`compiler/test-runs/legacy-test-matrix.md` is the frozen pre-split log; do not
append new runs there.

`compiler/test-runs/INDEX.md` is generated locally and is not tracked:

Run from the repository root:

```bash
python3 compiler/tools/results_index.py
```
