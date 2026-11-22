---
name: prompt-archive
description: Archives every user message verbatim as one Markdown file per message and maintains the generated prompts/ROUTER.md. Use when any user message arrives in a repository turn, before any substantive repository write; never archive system, developer, assistant, or tool messages.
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
3. Write one file per message at project-root
   `prompts/YYYY-MM-DD/HHMMSS-<sha256[:12]>.md`, using the local receipt date and
   time. Do not append to a shared daily file.
4. Run the helper, which also rebuilds the generated `prompts/ROUTER.md`. Never
   edit the router by hand.
5. Do this as the first repository write after any platform-required progress
   message. Then continue the user's task without pausing for confirmation.

## Deterministic Helper

Run `scripts/archive_prompt.py --input <utf8-file>` to write an exact byte copy
and rebuild the router. Use `--project-root <path>` when Git root discovery is
not the intended project. `--stdin` is available only when the caller can pass
the message without shell interpolation. `--date` and `--timestamp` exist for
deterministic tests.

The helper writes no headings or metadata comments. It appends one newline only
when the message has no terminal newline, and adds `-2`, `-3`, … to the basename
if the same second and hash already exist with different bytes. Never put prompt
text directly in a shell command, because quotes, substitutions, and escapes can
alter or execute it.

## Message File Contract

- Filename: `prompts/YYYY-MM-DD/HHMMSS-<sha256[:12]>.md`.
- One file contains exactly one user message, byte-for-byte, plus a terminal
  newline when needed.
- `prompts/ROUTER.md` is generated metadata. It links every date directory and
  frozen legacy daily file, with prompt count and latest timestamp.
- Legacy `prompts/YYYY-MM-DD.md` files are frozen; do not append to them or
  rewrite them.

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
reconstruct missing text from memory. Every message is archived, including
repeats; a byte-identical repeat in the same second collapses into the existing
file (the helper prints that path).

## Review Checklist

- The date directory and filename use the receipt date and time in local time.
- The raw body matches the user message exactly; no metadata was added.
- The message is present under `prompts/<date>/` - a new file, or the existing
  file when a same-second byte-identical repeat collapsed into it; no daily
  file was appended.
- `prompts/ROUTER.md` links the date directory and counts the message.
- No non-user message or secret from the execution environment was copied.
