# Architecture Decision Records

This directory contains the architectural decision log for the project.
Each ADR documents one significant architectural decision, its context, and its consequences.

## Index

The local index `adrs/INDEX.md` is generated from ADR files; never edit or commit it.

Run from the repository root:

```sh
python3 agents-workflow/skills/adr-audit/scripts/adr_index.py
```

ADR-0001 to ADR-0003 concern the compiler runtime and its interaction
with the ITMO CLAB stand; they were decided together after the contract
of the loading service was measured rather than read off the vendor SDK:
see [R-RUNTIME-1](../specs/2026-10-12-clab-contract.md). ADR-0004 to
ADR-0006 extend the same runtime to the standalone SDK-1.1M with the
F427; see [R-RUNTIME-2](../specs/2026-10-29-standalone-f427.md).

New ADR: `ADR-YYYYMMDD-<slug>`, file `adrs/ADR-YYYYMMDD-<slug>.md`, H1
`# ADR-YYYYMMDD-<slug>: Title`. Legacy `ADR-0001` … `ADR-0006` are frozen.
On collision, append `-2`, `-3`, … to the slug and ID.

## How to add a new ADR

1. Copy the template from `agents-workflow/skills/adr-audit/references/adr-templates.md`.
2. Name the file `ADR-YYYYMMDD-<slug>.md` and the H1
   `# ADR-YYYYMMDD-<slug>: Title`.
3. Fill in all sections.
4. Run `python3 agents-workflow/skills/adr-audit/scripts/adr_index.py`; do not
   edit the generated `adrs/INDEX.md`.
5. Commit with message: `docs(adr): add ADR-YYYYMMDD-<slug> <title>`
