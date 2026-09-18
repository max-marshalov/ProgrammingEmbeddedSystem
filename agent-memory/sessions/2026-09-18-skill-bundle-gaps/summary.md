# Summary

Research: `research/notes/final_report_skill-bundle-gaps-20260918.md` (hyperresearch
light tier; primary sources: agentskills.io spec, Anthropic skill-authoring
best practices, Claude Code skills reference, Z.ai GLM docs + zai-org/GLM-skills).

## Delivered

**Discovery (F1).** Added `skill_forge.py agents link|unlink|status`. It links
`.claude/skills` (Claude Code, GLM coding agents, OpenCode, OpenClaw) and
`.agents/skills` (Codex) to the bundle and creates the root `CLAUDE.md` pointer,
gitignored via a managed block. Before this, no agent discovered any skill.

**Validator (F2/F5).** `skill_forge.py validate` is now selected by
`metadata.kind` and enforces the spec: name charset, description <=1024 with no
XML-like tags and third person, `compatibility` <=500 and required for toolkits,
body <=500 lines, one-level references, resolvable links, unknown/host-specific
frontmatter keys. Fixed three validator bugs (body truncated at the first `---`
rule, flattened metadata keys counted as unknown, examples inside code fences
counted as placeholders). 17/20 failing -> 46/46 passing.

**Frontmatter.** All 20 authored skills now carry `license`, `metadata.kind`,
`metadata.hub` where applicable, and `compatibility` where an environment is
required. `graph_extract.py` derives `part-of` tree edges from `metadata.hub`
instead of a hardcoded list.

**Descriptions.** Rewrote 9 weak descriptions to carry explicit `Use when`
triggers and escape hatches (agent-memory/context-management,
code-review/refactoring, spec-workflow, adr-audit, knowledge-graph,
prompt-archive, skill-forge).

**Content.** issue-workflow +preconditions +no-GitHub fallback; code-review
+review workflow (real diff commands) +risk checklist; refactoring +
characterization-test method +verification loop +stop conditions; deep-research
+hyperresearch escalation +conflicting-source resolution; prompt-archive +secrets
rule; agent-memory +retention; context-management +boundary table; skill-forge
+evals-first step +frontmatter contract +surfacing; adr-audit compressed 261->104
lines with templates and decision categories moved to `references/`.

**Docs.** New `skills/AGENT-COMPAT.md` (per-host discovery, frontmatter
portability matrix, GLM notes, body-writing rules). AUTHORING.md, ROUTER.md,
TREE.md, VENDOR.md, both AGENTS.md files updated. Evals extended from 13 to all
20 authored skills plus both vendor sets.

**Vendor (F4).** Documented in VENDOR.md that 9 surfaced hyperresearch files are
unrendered templates carrying `<< p.* >>` scale placeholders.

## Verified

46/46 skills validate; 2 accepted body-length warnings. Graph rebuilds
(1185 nodes, 32 part-of edges). Four routing probes top-1 correct. All scripts
compile. No broken links. Nothing committed.

## Open

Live per-host routing pass (Claude Code + a GLM agent) against the new
trigger/near-miss fixtures is not done - recorded in
`skills/evals/2026-09-18-skill-bundle-gaps.md`.
