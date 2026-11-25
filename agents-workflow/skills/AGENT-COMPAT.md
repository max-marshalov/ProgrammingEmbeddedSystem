# Agent Compatibility

How the skills in this bundle reach each agent, and which parts of a skill are
safe to rely on. Companion to [`AUTHORING.md`](AUTHORING.md) (how to write a
skill) and [`VENDOR.md`](VENDOR.md) (external skill sets).

## Contents
- The portable surface
- Discovery: where each agent looks
- Frontmatter portability
- Writing bodies that survive every host
- GLM notes
- Verifying a host

## The portable surface

**`name` + `description` + the SKILL.md body + `references/` + `scripts/` is the
only thing every agent understands.** Everything else - `allowed-tools`,
`disable-model-invocation`, `model`, `context: fork`, `paths`, `hooks` - is a
host extension. Other hosts ignore it silently, which means a skill that depends
on one behaves differently per host with no error to tell you. Never make a host
extension load-bearing in a shared skill.

`license`, `compatibility` and `metadata` are part of the Agent Skills
specification, are accepted everywhere, and carry no behavior - they are safe.

## Discovery: where each agent looks

| Agent | Discovery path | Explicit invocation |
|---|---|---|
| Claude Code | `.claude/skills/<name>/SKILL.md` (project), `~/.claude/skills/` (personal), `<plugin>/skills/` | `/<name>` |
| Claude API / claude.ai | skill uploaded to the execution container | n/a |
| Codex | `.agents/skills/<name>/SKILL.md` (cwd upward, then `$HOME/.agents/skills`) | `$<name>` |
| GLM coding agents (Z.ai) | whatever the host harness uses - Claude Code, OpenCode, OpenClaw all read `.claude/skills/` | `/<name>` on Claude Code |

This bundle lives at `agents-workflow/skills/`, which is none of those paths.
`agents-workflow/optional/` and `agents-workflow/maintenance/` are intentionally
not linked. One command creates every routed surface as a local, gitignored link:

```bash
python3 agents-workflow/maintenance/skill-forge/scripts/skill_forge.py agents status
python3 agents-workflow/maintenance/skill-forge/scripts/skill_forge.py agents link
```

It links `.claude/skills` and `.agents/skills` to the routed bundle and creates
the root `CLAUDE.md` pointer (Claude Code loads `CLAUDE.md`; every other agent
loads `AGENTS.md`; both point at the same contract). Run it once per clone, per
machine. Relink only after moving the bundle itself: each surface is an absolute
link to `agents-workflow/skills/`, so adding or deleting a skill inside it is
visible without relinking.

Until those surfaces exist, no agent *discovers* these skills - it can only read
them as files when told to.

## Frontmatter portability

| Key | Spec | Claude Code | Codex | GLM harnesses | Use in this bundle |
|---|---|---|---|---|---|
| `name`, `description` | required | yes | yes | yes | always |
| `license` | optional | accepted | accepted | accepted | yes |
| `compatibility` | optional (≤500 chars) | accepted, not enforced | accepted | accepted | on any skill needing a tool or package |
| `metadata` (string map) | optional | accepted, ignored | accepted | accepted | `kind`, `hub` - drives `validate` and the tree |
| `allowed-tools` | experimental | enforced | ignored | Claude Code / OpenClaw only | avoid in shared skills |
| `disable-model-invocation`, `user-invocable`, `when_to_use`, `model`, `effort`, `context`, `agent`, `paths`, `hooks`, `argument-hint` | not in spec | supported | ignored | ignored off Claude Code | avoid; `validate` warns |

`skill_forge.py validate` enforces the spec limits (name charset, description
≤1024 chars with no XML-like tags, `compatibility` ≤500, body ≤500 lines) and
warns when a host extension appears.

## Writing bodies that survive every host

- **Name actions, not host tools.** "Search the repository for X" works
  everywhere; "use the Grep tool" is wrong on a host whose tool has another name.
  Fully qualify MCP tools (`ServerName:tool_name`) when a skill really needs one.
- **Forward slashes only**, in every path, on every platform.
- **Commands over prose** for anything fragile. Every model in this list follows
  a numbered procedure with exact commands more reliably than a paragraph.
- **One default plus an escape hatch**, never a menu of options.
- **Stay inside the token budget.** Skill metadata is preloaded on every turn for
  every installed skill; bodies load on trigger. The routed bundle currently
  surfaces 11 skills, so descriptions are a standing cost in every session on
  every host; optional skills stay outside discovery.
- **No agent names in the body.** The body is agent-neutral; Codex presentation
  lives in `agents/openai.yaml`, and host-specific notes live in this file.

## GLM notes

GLM coding models (Z.ai / Zhipu, GLM-4.6 and later) are consumed through
Anthropic-compatible harnesses - the GLM Coding Plan runs inside Claude Code, and
Z.ai's own skill collection targets Claude Code, OpenCode and OpenClaw. **No
GLM-specific skill format exists and none is needed**: GLM reads the same
`SKILL.md` from the same `.claude/skills/` surface.

What genuinely differs:

- **Context budget.** GLM-4.6/4.7 carry a 200K-token context. The preloaded
  descriptions of 11 routed skills plus a 500-line body plus repo files take a larger
  share of that than of a larger window, so description and body economy matter
  more here, not less. Prefer references over inline detail.
- **Host extensions are ignored** when the harness is not Claude Code, so a skill
  relying on `allowed-tools` for safety is unprotected there. Put the rule in the
  body as an instruction as well.
- **Structured tool calling is native**, and these models are tuned for agentic
  loops: checklist-and-command instructions transfer well, open-ended prose least.
- **Model-specific skills exist upstream** (`zai-org/GLM-skills`, installed with
  `npx clawhub@latest install <skill>`). If one is adopted here, vendor it as a
  submodule per `VENDOR.md`; do not copy it into `skills/`.

## Verifying a host

1. `skill_forge.py agents status` - the surfaces exist.
2. Start the agent and confirm it lists the skills (Claude Code: type `/`; Codex:
   `$`), and that the intended skill appears for a trigger prompt from
   `skills/evals/routing-smoke.md`.
3. Run one trigger and one near-miss per changed skill; a near-miss that fires is
   a description overlap, not a host problem.
4. Record the result in `skills/evals/` with the host and model named - routing
   behavior is model-dependent, so an eval without a model name is not a result.
