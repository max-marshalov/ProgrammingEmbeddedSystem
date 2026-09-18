# What is missing from the agents-workflow skill bundle (2026-09-18)

Run: `research/runs/skill-bundle-gaps-20260918/` · tier: light · 20 authored skills + 26 vendor surfaces.

## 1. Standard-level gaps in the bundle

The Agent Skills specification allows six frontmatter keys; the bundle uses two.

| Key | Spec constraint | Bundle today |
|---|---|---|
| `name` | ≤64 chars, `[a-z0-9-]`, no leading/trailing/double hyphen, == dir name | used, compliant |
| `description` | ≤1024 chars, what + when | used |
| `license` | optional | unused |
| `compatibility` | ≤500 chars, environment requirements | unused — yet 7 skills need `python3`, `graphviz`, `gh`, or PyPI packages |
| `metadata` | string→string map, client-defined | unused — the hub/branch tree and skill kind live only in prose |
| `allowed-tools` | space-separated, experimental | unused |

Sources: <https://agentskills.io/specification>, <https://platform.claude.com/docs/en/agents-and-tools/agent-skills/best-practices>.

Findings:

- **F1 — no discovery path for any agent.** There is no `.claude/skills/`, no `.agents/skills/`, and no root `CLAUDE.md`. `AGENTS.md` claims "Claude Code loads it via the `CLAUDE.md` pointer" — that file does not exist. Skills are therefore readable only if the agent is told to read files; none of them are *discoverable* (metadata preloaded, `/name` invocation). This is the single highest-impact defect.
- **F2 — the repo's own validator rejects its own skills.** `skill_forge.py validate` requires `## Default Approach`, `## Testing`, `## Review Checklist` on every skill. 17 of 20 authored skills fail: the gate was written for technology skills and applied to process skills. A validator that always fails is a broken feedback loop (the best-practices doc calls the validator loop one of the highest-value patterns).
- **F3 — no per-skill evaluations.** Anthropic's guidance is "build three evaluations before writing documentation"; `AUTHORING.md` mandates evals-first but `skills/evals/routing-smoke.md` covers 13 of 20 skills and none of the vendor sets.
- **F4 — vendor hyperresearch surfaces are unrendered templates.** 9 of the 19 surfaced files still contain `<< p.source_target >>`-style placeholders because they are the package's *templates*; `hyperresearch install` never rendered them into a vault. An agent reading `hyperresearch-2-width-sweep` gets literal placeholder text instead of numbers.
- **F5 — spec constraints unchecked.** Nothing verifies description length, body ≤500 lines, name charset, or one-level reference depth.
- **F6 — no agent-compatibility contract.** `AUTHORING.md` documents Claude and Codex. It says nothing about which frontmatter keys are portable, and nothing about GLM.

## 2. Per-skill content gaps and additions

| Skill | Gap | Addition |
|---|---|---|
| `code-review` | states a review *order* but never how to obtain the diff; no security lens as a first-class step | concrete inspection commands + secret/injection checks |
| `refactoring` | 49 lines; "build a safety net" with no method | characterization-test procedure, verification loop, stop conditions |
| `issue-workflow` | assumes `gh` + a GitHub remote always exist; 4 H2 sections | preconditions + offline/no-GitHub fallback |
| `deep-research` | no escalation path to the vendored `hyperresearch`; no rule for conflicting sources | escalation trigger + contradiction handling |
| `skill-forge` | does not teach the spec frontmatter, evals-first, or the spec gate it should enforce | frontmatter contract + evals-first step |
| `adr-audit` | 266-line body, all templates inline | template moved to `references/`, body compressed |
| `agent-memory` | sessions grow without bound; no retention rule | retention/pruning rule |
| `context-management` | description overlaps `agent-memory` (shadowing risk) | explicit escape hatch in both descriptions |
| `prompt-archive` | verbatim rule vs. secrets in the user's own text is undefined | explicit rule: archive verbatim, never echo into shell/logs |
| all | no machine-readable kind/hub; no environment requirements | `metadata.kind`, `metadata.hub`, `compatibility` |

## 3. Claude adaptation

Claude Code discovers skills from `.claude/skills/<name>/SKILL.md` (project), `~/.claude/skills/` (personal), and `<plugin>/skills/`. Metadata is preloaded every turn (~100 tokens/skill); the body loads on trigger. Claude Code additionally supports non-spec keys: `disable-model-invocation`, `user-invocable`, `when_to_use`, `allowed-tools`, `model`, `effort`, `context: fork`, `agent`, `paths`, `hooks`, `argument-hint`.

Required: a project `.claude/skills` surface + a root `CLAUDE.md`. Claude-only keys must stay out of SKILL.md bodies that other agents share.

## 4. GLM adaptation

GLM (Zhipu/Z.ai, GLM-4.6/4.7) is consumed by coding agents through an **Anthropic-compatible endpoint**: GLM Coding Plan runs *inside Claude Code*, and Z.ai's own skill collection (`zai-org/GLM-skills`) targets "Claude Code, OpenCode, OpenClaw, AutoClaw". So GLM inherits the same `SKILL.md` + `.claude/skills/` mechanics — no separate format is needed.

What does differ:

- **Context: 200K** (vs. Claude's larger window). 41 preloaded descriptions plus a 500-line body plus repo files is a materially larger fraction of GLM's budget → description and body economy matter more, not less.
- **Harness-specific keys are silently ignored** by OpenCode/OpenClaw and by non-Claude-Code harnesses; `allowed-tools` is enforced only by Claude Code and OpenClaw.
- **Tool naming**: a body that says "use the Grep tool" is wrong on a harness whose tool is named differently. Bodies must name *actions*, not host tool identifiers — the bundle already mostly does this.
- GLM-4.6/4.7 have native structured tool calling and are tuned for agentic loops, so checklist-and-command style instructions transfer well; open-ended prose transfers worst.

Sources: <https://docs.z.ai/guides/llm/glm-4.6>, <https://github.com/zai-org/GLM-skills>, <https://z.ai/blog/glm-4.7>.

## 5. Portability constraints

| Concern | Claude Code | Claude API / claude.ai | Codex | GLM (z.ai via Claude Code / OpenCode) |
|---|---|---|---|---|
| Discovery | `.claude/skills/` | uploaded skill container | `.agents/skills/` | same as host harness |
| Spec keys (`name`, `description`, `license`, `compatibility`, `metadata`) | accepted | accepted | accepted | accepted |
| `allowed-tools` | enforced | varies | ignored | Claude Code/OpenClaw only |
| `disable-model-invocation`, `context: fork`, `model`, `effort` | Claude Code only | no | no | ignored off Claude Code |
| Explicit invocation | `/name` | n/a | `$name` | `/name` on Claude Code |
| Network in skill scripts | yes | API: no network | yes | yes |

Portability rule for this repo: **`name` + `description` + body + `references/` + `scripts/` is the only universal surface.** Everything else is additive and must never be load-bearing.
