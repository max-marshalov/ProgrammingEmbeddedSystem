# Routing and validation self-check - 2026-09-18

Host: Claude Code. Model: Claude Opus 5. Scope: the gap-closing pass recorded in
`research/notes/final_report_skill-bundle-gaps-20260918.md`.

## Validation gate

`skill_forge.py validate` over all 46 surfaced skills: 46 OK, 0 failures.
Two body-length warnings remain and are accepted (both far under the 500-line
spec ceiling): `document-intelligence` 221 lines, `skill-forge` 192 lines.

Before this pass the same command failed on 17 of 20 authored skills - it applied
the technology-skill section template to process skills. The gate is now selected
by `metadata.kind` and additionally enforces the spec limits (name charset,
description ≤1024 with no XML-like tags, `compatibility` ≤500, body ≤500 lines,
one-level reference depth, resolvable links).

## Discovery

`skill_forge.py agents status`: `.claude/skills` linked, `.agents/skills` linked,
`CLAUDE.md` present. 46 skills resolve through the Claude surface. Before this
pass none of the three existed, so no agent discovered any skill.

## Graph routing (graph_query.py route)

| Intent | Top-1 | Expected |
|---|---|---|
| "restructure without changing behavior" | `refactoring` (16.5) | yes |
| "record architecture decisions" | `adr-audit` (15.0) | yes |
| "extract table from pdf" | `document-intelligence` (15.0) | yes |
| "commit these changes" | `git-workflow` (9.0) | yes, not `issue-workflow` |

`neighbors skill:software-craft` returns `code-review`, `refactoring`,
`kotlin-best-practices`, `compiler-engineering` as `part-of` - now derived from
each skill's `metadata.hub` rather than a hardcoded list.

## Not re-run here

The description rewrites (9 skills) change routing behavior and are only
partially covered by the graph router, which matches whole words against
`ROUTER.md` intents. The new trigger/near-miss fixtures in `routing-smoke.md`
still need one live pass per host - Claude Code and a GLM coding agent - before
the descriptions can be called settled.
