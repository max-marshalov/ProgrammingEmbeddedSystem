# Project agent instructions

Claude Code loads this file; every other agent loads `AGENTS.md`. Both point at
the same contract - read [AGENTS.md](AGENTS.md).

Two rules that apply to every turn, before anything else:

- **Never write to `docs/`.** It is human-authored source material. Read it and
  cite it; report suspected errors in the response or in `specs/`, never by
  editing the file.
- **Create the generated layer yourself** when the work needs it: `specs/`,
  `adrs/`, `agent-memory/`, `research/`, `knowledge-base/`, `prompts/`,
  `.agents/context/`, `tasks/`. Do not ask the user to pre-create them.

Skills are surfaced into `.claude/skills/` by
`python3 agents-workflow/skills/skill-forge/scripts/skill_forge.py agents link`.
Agent compatibility rules: `agents-workflow/skills/AGENT-COMPAT.md`.
Developer guide: [README.md](README.md).
