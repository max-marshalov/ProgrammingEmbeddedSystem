---
name: prompt-archive
description: Archives every user message verbatim in project-root daily Markdown files and maintains prompts/ROUTER.md. Use when any user message arrives in a repository turn, before any substantive repository write; never archive system, developer, assistant, or tool messages.
compatibility: Requires Python 3.11+ (standard library only)
license: Apache-2.0
metadata:
  kind: process
---

# Prompt Archive

Baseline process skill: preserve the user's exact message before substantive
repository work so later sessions can reconstruct the original request.

## Required Workflow

1. For every new user message, copy the complete message content verbatim. Keep
   spelling, whitespace, Markdown, URLs, and code unchanged; do not translate,
   summarize, normalize, redact, or repair it.
2. Archive only the user-role message. Never store system/developer instructions,
   assistant text, tool calls, tool results, hidden metadata, or chain-of-thought.
3. Append it once to project-root `prompts/YYYY-MM-DD.md`, using the local date
   at receipt time. A new local day creates a new file.
4. Update project-root `prompts/ROUTER.md` in the same change. It must link every
   dated file and show its prompt count and latest timestamp.
5. Do this as the first repository write after any platform-required progress
   message. Then continue the user's task without pausing for confirmation.

## Deterministic Helper

Run `scripts/archive_prompt.py --input <utf8-file>` to append an exact byte copy
and rebuild the router. Use `--project-root <path>` when Git root discovery is
not the intended project. `--stdin` is available only when the caller can pass
the message without shell interpolation.

The helper adds metadata comments around the raw body; those comments are not
part of the prompt. Never put prompt text directly in a shell command, because
quotes, substitutions, and escapes can alter or execute it.

## Daily File Contract

- Filename: ISO local date, `YYYY-MM-DD.md`.
- Multiple messages on one day append in arrival order.
- Each raw body is bounded by metadata comments containing timestamp, byte count,
  and SHA-256. The bytes between the opening comment's newline and the closing
  marker are the copied message, with only a separator newline added afterward
  when the message itself has no terminal newline.
- `ROUTER.md` is generated metadata. Never place prompt content in it.

## Secrets Inside The User's Own Message

The verbatim rule wins: archive the message exactly as sent, including anything
that looks like a credential. Redacting it would destroy the record and would not
un-leak the value. What changes is handling:

1. Write it through the helper, never through a shell argument - quoting a secret
   into a command line leaks it into shell history and process listings.
2. Do not echo it back, quote it in the response, or copy it into memory, specs,
   commits, or logs.
3. Tell the user once, plainly, that the message contained what looks like a live
   credential and that `prompts/` is a tracked directory, so they can rotate it.

## Failure Handling

If archival fails, report the concrete path or encoding error and continue only
with read-only diagnosis until the archive can be written. Do not invent or
reconstruct missing text from memory. A repeated identical prompt is still a new
message and must be appended again.

## Review Checklist

- The dated filename uses the receipt date in local time.
- The raw body matches the user message exactly.
- The daily file contains one new entry for this turn.
- `prompts/ROUTER.md` links the file and has the correct count.
- No non-user message or secret from the execution environment was copied.
