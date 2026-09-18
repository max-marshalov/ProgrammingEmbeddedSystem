---
name: knowledge-graph
description: Builds and queries a single typed knowledge graph over memory, context, specs, ADRs, docs, code, and skills; routes work via the skill graph; and exports Graphviz .dot for queries and recorded reasoning traces. Use when you need context adjacent to a spec, session, or issue rather than keyword hits, when choosing skills by intent, when tracing spec-to-code-to-session dependencies, or when debugging the agent's own traversal.
compatibility: Requires Python 3.11+ (stdlib only); rendering .dot needs Graphviz on PATH
license: Apache-2.0
metadata:
  kind: toolkit
---

# Knowledge Graph

Materializes the relationships the repo already encodes implicitly (PR footers `Fixes #n` /
`Spec: R-XXX` / `Tasks Log:`, spec/tag indexes, ROUTER combinations, FSM order, code imports)
into one queryable typed graph. Spec: R-KG1.

stdlib-only Python; JSON cache at `agent-memory/.cache/graph.json`; DOT under
`agent-memory/exports/graph/`. Graphviz `dot` is only needed to render `.dot` to SVG/PNG.

## When to use
- Resuming work: find the context *adjacent* to a spec/session/issue, not just keyword hits.
- Choosing skills: `route "<intent>"` returns the primary skill + required combinations.
- Tracing dependencies: `path spec:R-X file:...` or `neighbors issue:42`.
- Debugging your own run: record a trace and render it as a diagram.

## Build / refresh
```
python skills/knowledge-graph/scripts/graph_build.py            # all corpora -> cache + stats
python skills/knowledge-graph/scripts/graph_build.py --no-code  # skip costly code corpus
python skills/knowledge-graph/scripts/graph_build.py --dot      # whole graph -> DOT
```
Queries auto-build/refresh the cache when sources are newer (mtime), so explicit build is
optional. Use `--no-cache` to force a rebuild.

## Query (retrieve-and-expand)
```
graph_query.py seed "keywords"                  # ranked entry-point nodes
graph_query.py related "topic" --hops 2 --dot   # adjacent context across corpora
graph_query.py neighbors spec:R-KG1 --hops 1    # one node's neighbourhood
graph_query.py path issue:42 file:src/X.java    # shortest relationship path
graph_query.py central --type spec --metric pagerank   # what matters most
graph_query.py route "Java implementation"      # skill graph routing
```
Node arguments accept an exact id (`spec:R-KG1`) or a fuzzy name (resolved by lexical seed).
Every traversal command accepts `--dot` to also write a Graphviz file.

## Routing via the skill graph
`route` matches the intent against each skill's `intents` (parsed from `ROUTER.md`) and
description, then expands `combines-with` / `precedes` / `gates` edges to surface the required
combination. `graph_build.py --emit-router` emits a graph-derived projection
(`skills/ROUTER.generated.md`) for drift-checking against the authored `ROUTER.md`;
`--emit-spec-index` prints a generated `specs/spec.md` index block.

## Debug traces (.dot)
```
graph_trace.py record --run <id> --event visit    --node spec:R-KG1
graph_trace.py record --run <id> --event expand   --node spec:R-KG1 --to skill:spec-workflow
graph_trace.py record --run <id> --event activate --node skill:spec-workflow --note "spec gate"
graph_trace.py record --run <id> --event fsm      --node issue:42 --to task:T-42
graph_trace.py render --run <id> --out trace-<id>
```
Events are numbered in order; `expand`/`fsm` draw edges, the dotted backbone shows the path
the agent actually took. Render: `dot -Tsvg <file>.dot -O`.

## Data model
Node id = `<type>:<key>`. Types: session, context-topic, decision, finding, spec, adr, doc,
file, symbol, skill, issue, task. Edge types: references, implements, fixes, logs, supersedes,
imports, tagged, co-occurs, derived-from, combines-with, routes-from, precedes, gates,
mentions. Full taxonomy and extraction rules: `references/data-model.md`.

## Guardrails
- Keep traversal bounded: default hops ≤ 2 and `--top` per layer — do not dump huge subgraphs
  into context.
- Code edges are regex-derived (navigation aid), not compilation-accurate; do not treat
  `imports` as a complete dependency analysis.
- `ROUTER.md` and `AGENTS.md` are authored sources the graph parses; the `specs/spec.md`
  index block and `ROUTER.generated.md` are generated cross-checks, do not hand-edit those.
- The graph informs decisions; it does not execute them.
