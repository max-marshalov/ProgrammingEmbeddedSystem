# Scaffold

## User Prompt

# Context from my IDE setup:

## Active file: prompts/2026-09-18.md

## Open tabs:
- 2026-09-18.md: prompts/2026-09-18.md

## My request:
используй hyperresearch и дополни компиляторный скилл best practies по ATNLR4

## Run config

- vault_tag: `antlr4-compiler-skill-20260918`
- query_file_path: `research/runs/antlr4-compiler-skill-20260918/query.md`
- modality: synthesize
- pipeline tier: light
- response format: structured
- citation style: inline

## Rationale

The request is bounded to enriching one existing skill with ANTLR4 engineering
guidance. It needs broad primary-source coverage but no contested thesis, forecast,
or dissertation-scale synthesis.

## Execution note

The vendored CLI could not bootstrap: the environment runs unsupported Python
3.14 and lacks the `typer` dependency. The light-tier step skills were executed
manually: decomposition, official-source width sweep, structured draft, polish,
and readability audit. The Hyperresearch CLI ship gate was therefore unavailable.

Post-run update: Hyperresearch 0.9.0 was later installed from the pinned vendored
commit with `uv` under an isolated Python 3.13.15 environment. This historical run
was not retroactively reclassified as CLI-verified.
