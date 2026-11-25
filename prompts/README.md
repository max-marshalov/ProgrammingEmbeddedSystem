# Prompt archive

This directory is a historical, verbatim record of user messages. It is no
longer written automatically: agents add a message only when the user explicitly
asks for it.

## Layout

- `YYYY-MM-DD/HHMMSS-<sha256[:12]>.md` - one user message, exact bytes, local
  receipt date and time.
- `YYYY-MM-DD.md` - frozen legacy daily files. Do not append to or rewrite them.
- `ROUTER.md` - historical local index; gitignored, frozen, and never edited by
  hand. New files are not added to it.

## Rules

- Do not summarize, translate, normalize, redact, or repair an archived message.
- Do not store system/developer instructions, assistant text, tool calls,
  results, or hidden metadata.
- Existing files are frozen. Do not rewrite earlier entries.
- A message that contains a credential is still stored verbatim if the user
  explicitly requests archiving; rotate the credential and do not repeat it in
  memory, specs, commits, or logs.
