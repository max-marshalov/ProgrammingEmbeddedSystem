# ADR templates

## Contents
- ADR file template (Nygard + MADR hybrid)
- ADR index template
- Quality checklist for each ADR

## ADR Template (Nygard + MADR hybrid)

Save as `adrs/ADR-YYYYMMDD-<slug>.md`:

```markdown
# ADR-YYYYMMDD-<slug>: {Short title as an imperative verb phrase}

**Status**: {Accepted | Proposed | Deprecated | Superseded by ADR-YYYYMMDD-<slug> or ADR-NNNN}
**Date**: YYYY-MM-DD

## Context

{Describe the forces at play: technical constraints, team skills, external requirements,
hardware realities, timeline pressure, existing infrastructure. Value-neutral — just facts.
2–5 sentences or a short list.}

## Considered Options

* **{Option A}** — {one sentence description}
* **{Option B}** — {one sentence description}
* **{Option C}** — {one sentence description}

## Decision

{State the choice in active voice: "We use / We chose / We decided to…"}

{Explain *why* this option was chosen over the others. 2–4 sentences.}

## Consequences

**Positive:**
* {What becomes easier or better.}
* {What risk is eliminated.}

**Negative:**
* {What becomes harder or more constrained.}
* {What future option is foreclosed.}

**Neutral:**
* {What changes but is neither good nor bad.}

## Alternatives Rejected

### {Option B}
{Why it was not chosen. 1–3 sentences.}

### {Option C}
{Why it was not chosen. 1–3 sentences.}

## Related

* Supersedes: —
* Superseded by: —
* Related ADRs: ADR-YYYYMMDD-<slug> or legacy ADR-NNNN ({reason for link})
```

## ADR Index

`adrs/README.md` is a tracked policy page. The table lives in the generated,
uncommitted `adrs/INDEX.md`:

```sh
python3 agents-workflow/skills/adr-audit/scripts/adr_index.py
```

New files use `adrs/ADR-YYYYMMDD-<slug>.md` with H1
`# ADR-YYYYMMDD-<slug>: Title`. Legacy `NNNN-*.md` files (IDs `ADR-NNNN`) are frozen; on collision,
append `-2`, `-3` to the slug and ID. Never edit or commit `adrs/INDEX.md`.

## Quality Checklist for Each ADR

Before considering an ADR done, verify:

- [ ] Title is a short imperative verb phrase (not a question, not a noun).
- [ ] Status is set correctly.
- [ ] Context explains *why* a decision was needed — not *what* was decided.
- [ ] Context is value-neutral (no "unfortunately" or "obviously").
- [ ] At least two options were considered (even if one was trivially wrong).
- [ ] Decision starts with "We use…" or "We chose…" in active voice.
- [ ] Decision explains *why* this option, not just *what* it is.
- [ ] Consequences lists at least one positive and one negative outcome.
- [ ] No implementation detail that belongs in code comments.
- [ ] A future developer who reads only this ADR understands the shape of the system.
