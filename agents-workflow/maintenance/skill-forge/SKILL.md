---
name: skill-forge
description: Creates, validates, and registers a new skill, and surfaces the skill set where each agent discovers it. Use when a task needs a domain or technology skill that skills/ does not have, when the routing table returns no match, or when Claude, Codex, or GLM agents need the discovery surfaces refreshed. Researches best practices first, then scaffolds from the canonical template and registers into ROUTER.md and the knowledge-graph.
compatibility: Requires Python 3.11+ (standard library only)
license: Apache-2.0
metadata:
  kind: process
---

# Skill Forge

Maintenance tool: this directory is not routed or discovered. Use it only when
the task is to create, validate, register, or surface a skill.

Use when the task requires a technology or framework for which no skill exists yet.
Do not improvise best practices from memory — forge a proper, evidence-backed skill first.

## When to use

- A user asks to implement, review, or debug code in a technology not in `skills/`.
- The routing table returns no match for the required domain skill.
- `skill_forge.py check <tech>` returns exit 1 (not found).

## Full workflow

### Step 0 — Check existence (always first)

```bash
python maintenance/skill-forge/scripts/skill_forge.py check "Go"
# exit 0 → skill exists, use it; exit 1 → forge it
```

### Step 1 — Local knowledge first

```bash
python skills/deep-research/scripts/deep_research.py local-first "Go best practices"
python maintenance/knowledge-graph/scripts/graph_query.py seed "Go" --type knowledge
```
If local KB has sufficient evidence → skip web search; use findings directly in Step 3.

### Step 2 — Research (if local KB insufficient)

```bash
python skills/deep-research/scripts/deep_research.py plan "Go best practices"
python skills/deep-research/scripts/deep_research.py search "Go idioms patterns error handling" --preset general
python skills/deep-research/scripts/deep_research.py search "Go testing concurrency stdlib"
```
Separate confirmed facts from assumptions. Collect ≥ 5 source cards (T1/T2 preferred).

### Step 3 — Store findings in knowledge library

```bash
python skills/deep-research/scripts/deep_research.py store-findings \
  --topic "Go best practices" \
  --finding "Go errors are values; use fmt.Errorf with %w for wrapping" \
  --source "https://go.dev/blog/errors-are-values" --trust T1
# repeat for each key finding
```

### Step 3.5 — Write the evaluations first

Before writing any body text, add to `skills/evals/routing-smoke.md`: **three
trigger prompts** the skill must win and **one near-miss** it must lose. If you
cannot phrase triggers that no existing skill answers, the skill overlaps one
that exists - extend that one instead and stop here.

Evaluations are the source of truth for whether the skill works; the body is
written to pass them, not the other way round.

### Step 4 — Scaffold the skill

```bash
python maintenance/skill-forge/scripts/skill_forge.py scaffold go-best-practices
```
Opens `skills/go-best-practices/SKILL.md` with the canonical template.
**Fill every placeholder** using the research findings from Steps 2–3.
Follow the section guidance in `maintenance/skill-forge/references/skill-template.md`.

### Step 5 — Validate (before registering)

```bash
python maintenance/skill-forge/scripts/skill_forge.py validate go-best-practices
# must exit 0; fix any remaining <!-- placeholders -->
```

### Step 6 — Register

```bash
python maintenance/skill-forge/scripts/skill_forge.py register go-best-practices \
  --intent "Go implementation"
```
This automatically:
- Inserts a row into ROUTER.md (Primary Intent table)
- Rebuilds the knowledge-graph cache (new `skill:go-best-practices` node)

The skill's frontmatter `description` is the primary routing mechanism - make
sure it states what the skill does and when to use it, with specific triggers.

### Step 7 — Commit and use

```bash
git add skills/go-best-practices/ skills/ROUTER.md
git commit -m "feat: add go-best-practices skill"
# Now activate and use the skill for the original task
```

## Frontmatter Contract

Only `name` and `description` are required, and they are the only two fields
every agent understands. Fill them as the routing contract; add the optional
spec keys when they carry real information.

```yaml
---
name: go-best-practices          # == directory name, a-z 0-9 -, <= 64 chars
description: >-                  # <= 1024 chars, third person, what + WHEN + triggers
  Writes, reviews, and refactors production Go. Use when the task is Go
  implementation, error wrapping, goroutine lifetime, or module layout;
  use software-craft for language-independent design questions.
compatibility: Requires Go 1.22+ and gopls      # only if the skill needs an environment
license: Apache-2.0
metadata:
  kind: technology               # technology | discipline | process | toolkit
  hub: software-craft            # the parent in skills/TREE.md, if it has one
---
```

- `metadata.kind` selects which section gate `validate` applies - declare it.
- `metadata.hub` is the tree edge; it must match the parent line in the body.
- Do **not** put host-specific keys (`allowed-tools`, `disable-model-invocation`,
  `model`, `context: fork`) in a shared skill - other agents ignore them and the
  skill then behaves differently per host. See `skills/AGENT-COMPAT.md`.
- Never use angle brackets in `name` or `description`.

## Surfacing Skills To Agents

A skill that no agent can discover is a file, not a skill. After adding one,
make sure the discovery surfaces exist:

```bash
python maintenance/skill-forge/scripts/skill_forge.py agents status   # which surfaces exist
python maintenance/skill-forge/scripts/skill_forge.py agents link     # create them
```

This links the bundle into `.claude/skills/` (Claude Code, GLM coding agents,
OpenCode, OpenClaw) and `.agents/skills/` (Codex), and creates the `CLAUDE.md`
pointer. The links are local-only and gitignored; re-run after adding a skill on
a machine that has never been linked.

## Quality bar for a new skill

| Requirement | Check |
|---|---|
| No unfilled `<!-- placeholders -->` | `validate` command |
| ≥ 5 H2 sections present | `validate` command |
| `## Default Approach`, `## Testing`, `## Review Checklist` present | `validate` command |
| ≥ 3 T1/T2 source cards in `references/` file | Manual check |
| Evidence-backed content (not from LLM memory alone) | `deep-research` step |
| Registered in ROUTER.md + knowledge-graph | `register` command |
| 3 triggers + 1 near-miss in `skills/evals/routing-smoke.md` | Manual check (Step 3.5) |
| `metadata.kind` declared; body within the kind's section gate | `validate` command |
| Discoverable by every agent in use | `agents status` |

## Commands reference

```bash
skill_forge.py check  <tech>              # does a skill exist? (exit 0=yes, 1=no)
skill_forge.py list                       # list all registered skills
skill_forge.py scaffold <name>            # create skill dir + SKILL.md template
skill_forge.py validate <name>            # quality gate before registering
skill_forge.py register <name>            # wire into ROUTER.md + rebuild graph
  [--intent "Go implementation"]          #   intent phrase for router table
  [--force]                               #   register even with warnings
  [--no-graph]                            #   skip knowledge-graph rebuild

skill_forge.py agents status              # which agent discovery surfaces exist
skill_forge.py agents link                # create .claude/skills, .agents/skills, CLAUDE.md
skill_forge.py agents unlink              # remove them (skills stay in the bundle)
skill_forge.py vendor link                # surface vendored submodule skills
```

## Template reference

Canonical template: `maintenance/skill-forge/references/skill-template.md`
Authoring rules (format, descriptions, tools): `skills/AUTHORING.md`

Domain skill layout:
```
skills/<name>/
  SKILL.md                               ← filled template; main skill doc
  references/official-<tech>-guidance.md ← source cards from deep-research
  agents/openai.yaml                     ← optional OpenAI agent spec
  scripts/                               ← optional helper scripts
```

## Guardrails

- **Never write a skill from memory alone.** Always run `deep-research` first; store findings.
- **Never register without validating.** Unfilled placeholders become agent errors downstream.
- The forged skill follows the same scaling rules as everything else (see
  `AGENTS.md`): pair it with `agent-memory` for non-trivial work.
- If the technology is niche (< T2 sources available), note the evidence gap explicitly in
  the skill's `## References` section.
- Treat the newly forged skill as **v0**: flag it for review after first real use.
