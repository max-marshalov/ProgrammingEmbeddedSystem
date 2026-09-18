---
name: graphviz-tools
description: Authors, validates, renders, composes, and reviews Graphviz DOT diagrams. Use for DOT syntax, layout-engine choice, clusters, ranks, edge routing, accessible SVG, JSON/xdot export, graph readability, or the bundled Graphviz scripts; use knowledge-graph to retrieve graph data, then graphviz-tools to visualize it.
compatibility: Requires Graphviz (dot and the selected engine) on PATH and Python 3.11+
license: Apache-2.0
metadata:
  kind: toolkit
---

# Graphviz Tools

Owns the visualization layer for `.dot` files produced by `knowledge-graph`,
`project-workflow`, or other tools. It does not decide which knowledge nodes are
relevant; retrieve/filter those first, then design and render the diagram here.

Requires a Graphviz installation (`dot` and the selected engine) on `PATH`.

## Default Approach

1. Identify the question the diagram must answer and reduce the input graph to
   the nodes and relationships needed for that question.
2. Choose the layout engine from graph topology, set a small visual vocabulary,
   and author stable semantic IDs before tuning coordinates or spacing.
3. Validate with the actual engine, render SVG, inspect the result, and iterate on
   structure before cosmetic attributes.

## DOT Authoring

- Use `digraph`/`->` for directional relationships and `graph`/`--` otherwise.
  Use `strict` only when parallel edges have no distinct meaning.
- Quote generated IDs and escape backslashes, quotes, and newlines. Keep a stable
  machine ID separate from the human `label`.
- Declare graph/node/edge defaults before objects that should inherit them; DOT
  applies defaults from the point of declaration.
- Use anonymous subgraphs with `rank=same` for rank constraints. Names beginning
  with `cluster` invoke the engine's cluster convention; clusters must form a
  hierarchy and have unique names.
- Prefer plain labels. Use record/HTML-like labels only for real ports or tabular
  structure and validate them with the target Graphviz version.

## Layout Engine Selection

| Topology / purpose | Engine |
|---|---|
| Directed hierarchy, pipeline, DAG, CFG | `dot` |
| Small undirected relationship map | `neato` |
| Medium force-directed network | `fdp` |
| Large undirected network | `sfdp` |
| Cycles or ring-like structures | `circo` |
| Radial tree around a root | `twopi` |
| Clustered array/structure | `osage` |
| Hierarchical area/treemap | `patchwork` |

Filter large graphs before layout. `sfdp` scales better than `dot` for large
flat networks, but changing engines changes supported attributes and semantics.

## Readability And Interaction

- Encode one primary distinction with shape and one secondary distinction with
  color. Do not require color alone to recover meaning.
- Use short labels, explicit edge verbs when direction is not obvious, and a
  legend only when the encoding cannot explain itself.
- Tune `rankdir`, `nodesep`, `ranksep`, `constraint`, `weight`, and grouping before
  fixed positions. Avoid invisible edges unless their layout purpose is documented.
- `splines=ortho` does not handle ports or edge labels reliably; use it only after
  checking the rendered diagram. Force-directed splines require non-overlap.
- For interactive SVG, set stable `id`, useful `tooltip`, and intentional `URL`/
  `target`. Treat link destinations as output data and validate them.
- Prefer SVG for review/docs, `svg_inline` for supported web embedding, PDF for
  print, PNG only for raster consumers, and JSON/xdot for layout-aware tooling.

## Bundled Scripts

All commands are relative to `agents-workflow/` and default outputs to
`agent-memory/exports/graph/` unless an explicit path is supplied.

```bash
python skills/graphviz-tools/scripts/gv_render.py graph.dot --validate
python skills/graphviz-tools/scripts/gv_render.py graph.dot --format svg --engine dot
python skills/graphviz-tools/scripts/gv_render.py graph.dot --format json
python skills/graphviz-tools/scripts/gv_annotate.py graph.dot --title "Dependencies" --render svg
python skills/graphviz-tools/scripts/gv_compose.py a.dot b.dot --out overview.dot --render svg
python skills/graphviz-tools/scripts/gv_templates.py architecture --layers "API,Domain,Storage" --render svg
```

`gv_compose.py` is a lightweight DOT composer, not a full parser. Inputs must use
globally unique node IDs; validate and visually inspect composed output. For
arbitrary complex/nested third-party DOT, prefer upstream Graphviz tooling or
compose the source graph structurally before serialization.

## Testing And Validation

- Syntax-check with the exact layout engine: `gv_render.py file.dot --validate
  --engine <engine>`. Parser success does not prove a readable layout.
- Inspect SVG for clipped labels, overlaps, ambiguous crossings, tiny text,
  missing fonts, broken links/tooltips, and sensible reading order.
- Test generated DOT with quotes, Unicode, multiline labels, empty graphs,
  parallel edges, clusters, and IDs that resemble keywords.
- For deterministic CI, compare semantic DOT/JSON structure or render success;
  avoid pixel snapshots across Graphviz/font/platform versions.
- Use `dot -Tcanon` for canonical DOT diagnostics and `-Tjson`/`-Txdot_json` when
  downstream tests need laid-out objects or source-only graph structure.

## Review Checklist

- Diagram scope answers one question and omits irrelevant nodes/edges.
- Engine matches topology; engine-specific attributes are valid for it.
- IDs are stable/escaped; labels and defaults have intentional inheritance.
- Clusters, ranks, compound edges, and spline modes render as intended.
- Color/shape/text remain legible and SVG metadata is useful.
- DOT validates with the selected engine and the final artifact was inspected.

## References

- Official source cards and detailed attribute notes:
  [references/official-graphviz-guidance.md](references/official-graphviz-guidance.md)
