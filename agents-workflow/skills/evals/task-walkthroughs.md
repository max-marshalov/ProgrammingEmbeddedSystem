# Skill Functional Walk-Throughs

Use these fixtures after compression to confirm behavior survives the token diet.

## Tiny Git/Doc Task
- Prompt: "Commit and push the current documentation-only changes."
- Expected skills: `agent-memory` in stub mode, `git-workflow`.
- Expected behavior: inspect status/diff, watch for sensitive files, commit/push only requested changes, final memory note.

## Research/Recommendation Task
- Prompt: "Research whether this protocol change is safe and recommend a rollout."
- Expected skills: `agent-memory`, `deep-research`, optional `brainstorming`.
- Expected behavior: local evidence first, targeted external sources, compact source cards, recommendation with risks and verification.
