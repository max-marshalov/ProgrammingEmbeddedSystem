# T-20261125-agent-workflow-cleanup: Селективная маршрутизация навыков

Status: done. Specs: none.
Why: 17 routed skills, обязательный `prompt-archive` на каждый turn и
обязательные комбинации навыков отвлекали агентов на побочную работу и
раздували preloaded-метаданные.

## Scope

- `agents-workflow/skills/skill-forge` и `knowledge-graph` перенесены в
  `agents-workflow/maintenance/`; `document-intelligence` — в
  `agents-workflow/optional/`.
- `task_index.py`, `adr_index.py` и ADR-шаблон вынесены в `maintenance/`.
- Удалены `prompt-archive`, `project-workflow`, `adr-audit`.
- Переписаны `AGENTS.md`, `ROUTER.md`, `TREE.md`, README и smoke-тесты:
  11 routed-навыков, `issue-workflow` — opt-in, `prompts/` — исторический
  архив.
- Исправлены 15 замечаний независимого review.

## Verification

- `skill_forge.py validate` — 11/11 routed-навыков.
- `agents status` — обе discovery-поверхности `linked`, `CLAUDE.md` есть.
- `graph_build.py --emit-router` — граф построен, `ROUTER.md` не перезаписан.
- Routing smoke — 11 routed + 6 shadowing, top-1 совпал.
- `git diff --check`, `git show --check` — чисто.
