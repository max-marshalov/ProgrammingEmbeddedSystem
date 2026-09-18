# Spec analysis

- F1 no discovery surface (`.claude/skills`, `.agents/skills`, root `CLAUDE.md`) — must fix.
- F2 `skill_forge.py validate` fails 17/20 authored skills (template gate applied to process skills).
- F3 evals cover 13/20 skills.
- F4 vendored hyperresearch surfaces carry unrendered `<< >>` placeholders.
- F5 no spec-constraint checks (description length, body length, name charset).
- F6 no agent-compatibility contract (Claude / Codex / GLM).
- Non-goals: rewriting vendor content; changing skill routing semantics.
- Acceptance: every authored skill validates; all three agent surfaces exist and are
  gitignored; compat matrix documented; evals cover every authored skill.
