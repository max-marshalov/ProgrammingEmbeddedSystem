# Project agent instructions

Read [agents-workflow/AGENTS.md](agents-workflow/AGENTS.md) before working in this
project. The installed skill catalog is
[agents-workflow/skills/ROUTER.md](agents-workflow/skills/ROUTER.md).

Skill paths in the bundle are relative to `agents-workflow/`; run its Python
helpers from that directory. Project memory, specs and research belong at the
project root. Vendor submodules are registered in the root `.gitmodules`.

## Directory ownership (non-negotiable)

- **`docs/` is human-authored input. The agent MUST NOT write to it** - no edits,
  no reformatting, no additions, no deletions, no "cleanup". Read it and cite it
  (file + page/section); if a document looks wrong, say so in the response or in
  `specs/`, and leave the file untouched. It is the primary source: once a model
  writes into it, nobody can tell the original from a hallucination.
- **The agent owns the generated layer and MUST create it** as the work requires
  it - do not ask the user to pre-create these, and do not skip them: `specs/`
  (`spec-workflow`), `adrs/` (`adr-audit`), `agent-memory/` (`agent-memory`),
  `research/` (`deep-research`), `knowledge-base/` (`deep-research`), `prompts/`
  (`prompt-archive`), `.agents/context/` (`context-management`), `tasks/` +
  `TASKS.md` (`project-workflow`, `issue-workflow`).

Developer-facing guide to the same layout: [README.md](README.md).

Initialize from the project root:

```bash
git submodule update --init --recursive
python3 agents-workflow/skills/skill-forge/scripts/skill_forge.py vendor link
python3 agents-workflow/skills/skill-forge/scripts/skill_forge.py agents link
```

The second command makes the skills *discoverable*: it links `.claude/skills`
(Claude Code, GLM coding agents, OpenCode, OpenClaw) and `.agents/skills`
(Codex) to the bundle and creates the `CLAUDE.md` pointer. Both links are
local-only and gitignored. Verify with `skill_forge.py agents status`; the
per-host support matrix is
[agents-workflow/skills/AGENT-COMPAT.md](agents-workflow/skills/AGENT-COMPAT.md).
