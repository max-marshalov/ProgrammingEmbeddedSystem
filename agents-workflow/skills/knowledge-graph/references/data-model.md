# Knowledge Graph Data Model (R-KG1)

Single typed directed multigraph. Node id is `<type>:<key>`. Built incrementally from repo
sources; cached at `agent-memory/.cache/graph.json`.

## Node types

| Type | Key | Source |
|---|---|---|
| `session` | session dir name | `agent-memory/sessions/<name>/` |
| `spec` | spec id (`R-XXX`) | `specs/*.md` (`Spec ID:` line or filename) |
| `adr` | `NNNN` or `ADR-YYYYMMDD-<slug>` | `adrs/NNNN-*.md` / `adrs/ADR-*.md` |
| `doc` | relpath | `docs/**/*.md` |
| `file` | relpath | source files (Java/C/C++/Python) |
| `symbol` | `relpath::name` | top-level class/def (Java, Python) |
| `skill` | frontmatter `name` | `skills/*/SKILL.md` |
| `issue` | number | `#n` / `Fixes #n` references |
| `task` | `T-n` or `T-YYYYMMDD-<slug>` | `tasks/T-*.md` / bare references |

`issue`/`task`/`spec` nodes can be created as stubs when referenced before their file exists.

The `context` corpus is **dormant**: `graph_extract.py` still scans
`.agents/context/` for `context-topic`, `decision`, and `finding` nodes, and
skips it silently when the directory is absent. R-SKILLS-4 removed the
`context-management` skill, so nothing creates those directories today. The
scanner is left working on purpose - restoring the directory needs no code
change.

## Edge types

| Type | Meaning | Extracted from |
|---|---|---|
| `references` | generic mention/link | markdown links, `[[wikilinks]]`, spec mentions, skill cross-links, file→symbol (defines) |
| `implements` | realizes a spec | `Spec: R-XXX` in sessions/tasks/code |
| `fixes` | addresses an issue | `Fixes #n` / `#n` |
| `logs` | task log for work | `tasks/T-*.md` |
| `supersedes` | replaces | ADR supersession |
| `imports` | code dependency | Python `import`, Java `import`, C `#include "..."` |
| `tagged` / `co-occurs` | shared tags | `agent-memory/sessions/TAGS.md` |
| `derived-from` | item belongs to topic | decision/finding → context-topic |
| `combines-with` | required/recommended together | `AGENTS.md` §3 combinations |
| `routes-from` | (reserved) intent routing | intents stored as skill `attrs.intents` |
| `precedes` / `gates` | FSM / process order | `AGENTS.md` §5 FSM |
| `mentions` | weak reference | fallback wikilink resolution |

Edge weights (defaults in `graph_core.EDGE_STYLE`) bias traversal toward strong relations
(`implements`/`fixes`/`combines-with` heavy; `co-occurs`/`tagged` light).

## Retrieval = retrieve-and-expand
1. **Seed**: lexical scoring (`lexical_score`) over node label/path/text picks entry points
   (keeps the existing keyword behaviour as the door into the graph).
2. **Expand**: bounded BFS (`neighbors`) weighted by edge type, capped by `--hops` and `--top`
   per layer.
3. **Rank**: combine seed relevance + edge weight + centrality (`pagerank`) + recency.

This mirrors GraphRAG / Agent-as-a-Graph retrieve-and-expand, which outperforms flat keyword
retrieval on multi-hop questions while staying within the agent's context budget.

## Projections (generated, not hand-edited)
- `skills/ROUTER.md` ← `graph_build.py --emit-router` (intent table + combination clusters).
- `specs/INDEX.md` ← `skills/spec-workflow/scripts/spec_index.py`.

## Limits
- Code extraction is regex/ctags-style: approximate symbol and import resolution, no AST, no
  cross-language linking beyond name matching. Use for navigation, not dependency proofs.
- Build is single-process and in-memory; fine for repo-scale corpora.
