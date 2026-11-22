# Prompt archive

This directory is the verbatim record of user messages for this repository.
Agents write it through `prompt-archive`; humans read it.

## Layout

- `YYYY-MM-DD/HHMMSS-<sha256[:12]>.md` - one user message, exact bytes, local
  receipt date and time.
- `YYYY-MM-DD.md` - frozen legacy daily files. Do not append to or rewrite them.
- `ROUTER.md` - generated local index; it is gitignored and never edited by hand.

## Rules

- Archive the user-role message only. Never store system/developer instructions,
  assistant text, tool calls, results, or hidden metadata.
- Do not summarize, translate, normalize, redact, or repair the message.
- Use the helper, not shell interpolation:

  Run from the repository root:

  ```bash
  python agents-workflow/skills/prompt-archive/scripts/archive_prompt.py --input <utf8-file>
  ```

- The helper appends one newline only when the message lacks one, and rebuilds
  `ROUTER.md`.
- A message that contains a credential is still archived verbatim; rotate the
  credential and do not repeat it in memory, specs, commits, or logs.
