# Graphviz official guidance — source cards

Research date: 2026-09-18. Attribute and output support varies by installed
Graphviz version and plugins; verify with the target executable.

## Sources

| # | Primary source | Trust | Used for |
|---|---|---|---|
| G1 | [DOT language](https://graphviz.org/doc/info/lang.html) | T1 | grammar, directed edges, subgraphs, clusters, inheritance |
| G2 | [Layout engines](https://graphviz.org/docs/layouts/) | T1 | engine selection by topology |
| G3 | [`dot` layout](https://graphviz.org/docs/layouts/dot/) | T1 | hierarchical graphs, ranks, compound edges |
| G4 | [Graphviz attributes](https://graphviz.org/doc/info/attrs.html) | T1 | attribute scope and engine applicability |
| G5 | [`splines` attribute](https://graphviz.org/docs/attrs/splines/) | T1 | routing modes and limitations |
| G6 | [SVG output](https://graphviz.org/docs/outputs/svg/) | T1 | SVG, SVGZ, inline SVG, renderer tradeoffs |
| G7 | [JSON output](https://graphviz.org/docs/outputs/json/) | T1 | laid-out vs source-only JSON/xdot variants |
| G8 | [`tooltip` attribute](https://graphviz.org/docs/attrs/tooltip/) | T1 | interactive metadata in SVG/map output |
| G9 | [`pack` and `packmode`](https://graphviz.org/docs/attrs/pack/) | T1 | disconnected component packing |

## Confirmed findings

- DOT distinguishes directed and undirected graphs lexically and semantically;
  cluster behavior is a naming convention supported by layout engines [G1].
- Default attributes are inherited only by objects defined after the default, so
  declaration order can change rendering [G1].
- `dot` targets layered directed graphs, while `neato`/`fdp`/`sfdp`, `circo`, and
  `twopi` serve different undirected, cyclic, scale, and radial structures [G2,G3].
- Attributes list which graph objects and engines use them; unsupported tuning can
  be silently ineffective, so engine-aware review matters [G4].
- Orthogonal splines do not handle ports or edge labels, and force-directed spline
  routing requires non-overlapping nodes [G5].
- SVG is scalable and transformable; recent Graphviz versions also offer
  header-less `svg_inline` for embedding [G6].
- `json`/`json0` contain layout output, whereas `dot_json`/`xdot_json` represent
  input graph content without requiring layout [G7].
- Explicit tooltips improve HTML-like/record labels whose derived tooltip would be
  unhelpful [G8].
