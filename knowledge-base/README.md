# Knowledge Base

Verified facts with source cards, checked **before** going to the
internet or re-reading third-party code. An entry here is a claim
someone already paid for with an experiment.

## Index

`knowledge-base/INDEX.md` is generated locally from the flat cards and
`<topic>/` directories. It is gitignored; regenerate it with:

```bash
python agents-workflow/skills/deep-research/scripts/knowledge_library.py rebuild-index
python agents-workflow/skills/deep-research/scripts/knowledge_library.py rebuild-index --check
```

Do not add a hand-maintained catalogue here.

## How to add a fact

1. One card per subject, one entry per fact.
2. An entry states the claim, the value, the source, and **how it was
   verified** — stand or QEMU. An entry with no verification is not
   admissible here.
3. Source is a path into `docs/vendor/` with a line, or a named probe
   from `experiments/clab-probe/`. Never a recollection.
4. Contradictions are recorded as contradictions, with both sides and a
   verdict, not silently resolved.
5. Facts inferred rather than measured are marked as such and say what
   would settle them.

## What does not belong here

Hypotheses, including failed ones. Those stay in the verification log at
`experiments/clab-probe/HYPOTHESES.md`, which records all fourteen
hypotheses of the contract experiment with their outcome. This
directory keeps what survived; that file keeps what happened.

Requirements and design rationale are in `docs/requirements.md` and
`adrs/` respectively. This directory is neither.
