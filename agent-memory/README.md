# Agent memory

Session directories under `agent-memory/sessions/` are the source of truth. Each
directory holds the task context and outcome files described by the
`agent-memory` skill.

`agent-memory/LATEST.md` and `agent-memory/sessions/INDEX.md` are local generated
views. Do not edit, stage, or commit them. Rebuild both after changing a session:

Run from the repository root:

```sh
python3 agents-workflow/skills/agent-memory/scripts/memory_views.py
```

The script derives the title, status, summary, and update date from the session
files and Git history. It writes one-line `LATEST.md` and a four-column
`sessions/INDEX.md`; the latter is consumed by `repo_search.py`.
