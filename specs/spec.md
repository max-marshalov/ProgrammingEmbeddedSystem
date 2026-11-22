# Specs

Implementation specs live one per file. This page is the tracked policy, not the
catalogue.

## Index

`specs/INDEX.md` is generated locally from `specs/*.md` and
`specs/extensions/EXT-*.md`:

Run from the repository root:

```bash
python agents-workflow/skills/spec-workflow/scripts/spec_index.py
```

It is gitignored. Never hand-edit it or add an index table here.

## Changelog

Entries through 2026-11-16 are frozen in [CHANGELOG.md](CHANGELOG.md). A new
change appends a dated `## Changelog` entry to the changed spec itself.

## Language extension proposals

Proposals live in `specs/extensions/EXT-<TOPIC>-<n>.md`; their status is the
`**Статус:**` field in the proposal file. The process is in
`agents-workflow/skills/spec-workflow/references/language-extensions.md`.

## Rules

- Name files `specs/YYYY-MM-DD-short-task-slug.md`.
- A spec change and its changelog entry land in the same commit.
- `docs/` remains human-authored and is never edited by an agent.
- Do not add normative contracts to `compiler/`; link the spec instead.
