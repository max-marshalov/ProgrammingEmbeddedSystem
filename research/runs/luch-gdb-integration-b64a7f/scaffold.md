# Run scaffold — internal planning

## User Prompt (VERBATIM — gospel)

> # Context from my IDE setup:
>
> ## Open tabs:
> - 2026-10-29-gdb-integration.md: specs/2026-10-29-gdb-integration.md
> - original-debug-spec.md: research/inputs/gdb/original-debug-spec.md
> - ROUTER.md: prompts/ROUTER.md
> - volatile-luch-2026-10-29.md: research/notes/volatile-luch-2026-10-29.md
> - gdb-stm32-luch-2026-10-29.md: research/notes/gdb-stm32-luch-2026-10-29.md
>
> ## My request:
> создавай все необходимы ресерчи по своей спеке, со всеми ссылками, используй скилл hyperresearch

## Run config

- vault_tag: luch-gdb-integration-b64a7f
- query_file_path: research/runs/luch-gdb-integration-b64a7f/query.md
- modality: synthesize + collect
- profile/gear: full, default 55–80 sources, minimum 45
- pipeline_tier: full; response_format: structured; citation_style: inline Markdown links
- report: research/notes/final_report_luch-gdb-integration-b64a7f.md
- detailed dossiers: research/gdb-integration/
- immutable target spec input: specs/2026-10-29-gdb-integration.md

## Tier rationale

The user requests all research needed by a cross-cutting compiler/debugger integration spec, explicitly invoking hyperresearch. The work has disputed assumptions around LLVM versions, Unicode coordinates, variable locations, ARM unwind, launch/attach and artifact identity. Full review with adversarial critique is appropriate; this is not a request for dissertation scale.

## Wrapper requirements

All findings must link primary sources and identify spec sections/D01–D20; distinguish documented mechanism, project fact, proposal and untested experiment. Write Russian dossiers and a synthesis, keep human docs read-only. Correct demonstrably wrong assumptions in the draft spec with its index updated. Do not implement a compiler or claim hardware tests.

## Host adaptation

Pinned package: agents-workflow/vendor/hyperresearch @ d3011f2127a1b271a5cbf7ded3fac7595f91ba4a (v0.9.0), invoked via `python research/tools/hpr.py`. The globally installed binary resolves another project's editable install, so it is deliberately not used. Steps are rendered under .claude/skills and loaded as files in Codex (no native Skill tool). Available Codex subagents substitute for the Claude roster; concurrency is capped at three child agents. Do not fabricate unavailable Claude execution or independent evidence.

## Progress

- Bootstrap: initialized vault, restored root CLAUDE.md after CLI integration injection, installed only local rendered step skills; no global dependency change.
- 1–9: done; 85 source pages/files and 112 digest entries. Claims database ingestion has 103 unique claims (acceptance cross-references in the digest overlap).
- 10–16 and14.5: complete; actual run finish passed2026-11-10, manifest done. All5 critic findings and6 citation findings resolved. Source acquisition/host adaptations and citation-registration repair are documented in temp/resume-2026-11-10.md and the package README.
