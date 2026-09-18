# Agent Memory Retrieval

Load this only when locating prior work or debugging the retrieval scripts.

## Commands

```bash
python skills/agent-memory/scripts/repo_search.py recent --corpus all --top 8
python skills/agent-memory/scripts/repo_search.py search --corpus memory "query"
python skills/agent-memory/scripts/repo_search.py search --corpus specs "query"
python skills/agent-memory/scripts/repo_search.py search --corpus docs "query"
python skills/agent-memory/scripts/repo_search.py show --corpus memory <session>
python skills/agent-memory/scripts/repo_search.py tui --corpus all
python skills/agent-memory/scripts/repo_search.py export-resume-pack <session>
```

PowerShell wrappers:

```powershell
powershell -ExecutionPolicy Bypass -File .\skills\agent-memory\scripts\memory-search.ps1 search "query"
powershell -ExecutionPolicy Bypass -File .\skills\agent-memory\scripts\spec-search.ps1 "query"
powershell -ExecutionPolicy Bypass -File .\skills\agent-memory\scripts\docs-search.ps1 "query"
```

## Corpora
- `memory`: `agent-memory/sessions/`
- `specs`: `specs/`
- `docs`: `docs/`
- `all`: combined search

## Ranking Notes
- Exact slug/title matches first.
- Then purpose/task/summary metadata, derived tags, full text, and recency.
- Cache files live under `agent-memory/.cache/` and may be rebuilt.

Checklist:
- Search first.
- Open only the best matching files.
- Export a resume pack only for substantial resume work.
