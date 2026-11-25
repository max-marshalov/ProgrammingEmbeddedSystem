# Maintenance tools

This directory contains bundle infrastructure, not routed skills. It is outside
the discovery surfaces (`.claude/skills/`, `.agents/skills/`) and is loaded only
when its tool is needed.

- `skill-forge/` - create, validate, and register authored skills; refresh the
  per-host discovery links.
- `knowledge-graph/` - build, query, and trace the local knowledge graph.
- `scripts/task_index.py` - regenerate the local `tasks/INDEX.md`.
- `scripts/adr_index.py` - regenerate the local `adrs/INDEX.md`.
- `adr-template.md` - ADR template used by `adrs/README.md`.

Run commands from `agents-workflow/`:

```bash
python maintenance/skill-forge/scripts/skill_forge.py agents status
python maintenance/knowledge-graph/scripts/graph_build.py
python maintenance/scripts/task_index.py
python maintenance/scripts/adr_index.py
```

These tools are documented here, but they are not part of the routing table and
should not be loaded as skills.
