#!/usr/bin/env python3
"""Pre-built Graphviz diagram templates for common agent diagram types.

Templates:
  skill-map         – current session's skill graph (from knowledge-graph)
  trace             – agent reasoning trace (wraps graph_trace output)
  dependency        – dependency subgraph for a spec/module
  search-result     – visualize seed + neighbors from graph_query
  architecture      – layered architecture overview
  timeline          – session timeline (ordered events)

Usage:
  python gv_templates.py skill-map               # generate and open
  python gv_templates.py trace --run <id>        # wrap a trace
  python gv_templates.py dependency --node spec:R-KG1 --hops 2
  python gv_templates.py search-result --query "USB STM32"
  python gv_templates.py architecture --layers "Frontend,Backend,DB,Infra"
  python gv_templates.py timeline --events "start:read AGENTS.md,plan:brainstorm,code:impl"
  python gv_templates.py <template> --render svg  # also render
"""

from __future__ import annotations

import argparse
import sys
from datetime import UTC, datetime
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[3]
EXPORT_ROOT = REPO_ROOT / "agent-memory" / "exports" / "graph"

KG_SCRIPTS = REPO_ROOT / "skills" / "knowledge-graph" / "scripts"


def _esc(v: str) -> str:
    return v.replace("\\", "\\\\").replace('"', '\\"')


def _now() -> str:
    return datetime.now(UTC).isoformat(timespec="seconds").replace("+00:00", "Z")


def _write_dot(name: str, content: str, render_fmt: str = "") -> Path:
    EXPORT_ROOT.mkdir(parents=True, exist_ok=True)
    out = EXPORT_ROOT / f"{name}.dot"
    out.write_text(content, encoding="utf-8")
    print(f"[template] {out}")
    if render_fmt:
        sys.path.insert(0, str(Path(__file__).parent))
        from gv_render import render  # type: ignore
        rendered = render(out, render_fmt)
        print(f"[rendered] {rendered}")
    return out


# ---------------------------------------------------------------------------
# Template: skill-map
# ---------------------------------------------------------------------------

def tmpl_skill_map(args: argparse.Namespace) -> int:
    """Current repo skill graph from the knowledge-graph."""
    sys.path.insert(0, str(KG_SCRIPTS))
    try:
        from graph_build import load_graph  # type: ignore
        from graph_core import Graph  # type: ignore
    except ImportError as e:
        print(f"knowledge-graph not available: {e}", file=sys.stderr)
        return 1

    g = load_graph()
    skill_nodes = {n for n in g.nodes if n.startswith("skill:")}
    skill_edges = [e for e in g.edges
                   if e.src in skill_nodes and e.dst in skill_nodes
                   and e.type in ("combines-with", "precedes", "gates", "references")]
    dot = g.to_dot(node_ids=skill_nodes, edges=skill_edges,
                   title="Skill Map", rankdir="LR")
    _write_dot("skill-map", dot, args.render)
    return 0


# ---------------------------------------------------------------------------
# Template: trace
# ---------------------------------------------------------------------------

def tmpl_trace(args: argparse.Namespace) -> int:
    """Wrap graph_trace render for a named run."""
    sys.path.insert(0, str(KG_SCRIPTS))
    try:
        from graph_trace import cmd_render  # type: ignore
        import argparse as _ap
        inner = _ap.Namespace(run=args.run, out=f"trace-{args.run}")
        return cmd_render(inner)
    except ImportError as e:
        print(f"graph_trace not available: {e}", file=sys.stderr)
        return 1


# ---------------------------------------------------------------------------
# Template: dependency
# ---------------------------------------------------------------------------

def tmpl_dependency(args: argparse.Namespace) -> int:
    """Ego subgraph around a given node."""
    sys.path.insert(0, str(KG_SCRIPTS))
    try:
        from graph_build import load_graph  # type: ignore
        from graph_core import write_dot as wd  # type: ignore
    except ImportError as e:
        print(f"knowledge-graph not available: {e}", file=sys.stderr)
        return 1

    g = load_graph()
    start = args.node
    if start not in g.nodes:
        # fuzzy
        from graph_extract import lexical_score  # type: ignore
        from graph_extract import content_terms  # type: ignore
        terms = content_terms(start)
        best = max(g.nodes, key=lambda n: lexical_score(g.nodes[n], terms, start))
        print(f"Resolved '{start}' -> '{best}'")
        start = best
    nodes, edges = g.neighbors(start, hops=args.hops, top=10)
    dot = g.to_dot(node_ids=nodes, edges=edges, highlight_nodes={start},
                   title=f"Dependency: {start}", rankdir="LR")
    name = f"dep-{start.replace(':', '-').replace('/', '-')[:40]}"
    _write_dot(name, dot, args.render)
    return 0


# ---------------------------------------------------------------------------
# Template: search-result
# ---------------------------------------------------------------------------

def tmpl_search_result(args: argparse.Namespace) -> int:
    """Graph of the top seed nodes + 1-hop neighbours for a query."""
    sys.path.insert(0, str(KG_SCRIPTS))
    try:
        from graph_build import load_graph  # type: ignore
        from graph_extract import lexical_score, content_terms  # type: ignore
    except ImportError as e:
        print(f"knowledge-graph not available: {e}", file=sys.stderr)
        return 1

    g = load_graph()
    terms = content_terms(args.query)
    scored = sorted(
        ((n, lexical_score(g.nodes[n], terms, args.query)) for n in g.nodes if lexical_score(g.nodes[n], terms, args.query) > 0),
        key=lambda t: t[1], reverse=True,
    )[: args.seeds]
    all_nodes: set[str] = set()
    all_edges = []
    seed_ids = {n for n, _ in scored}
    for nid, _ in scored:
        v, e = g.neighbors(nid, hops=1, top=6)
        all_nodes |= v
        all_edges += e
    uniq = list({e.key(): e for e in all_edges}.values())
    dot = g.to_dot(node_ids=all_nodes, edges=uniq, highlight_nodes=seed_ids,
                   title=f"Search: {args.query}", rankdir="LR")
    safe_q = args.query.replace(" ", "-")[:32]
    _write_dot(f"search-{safe_q}", dot, args.render)
    return 0


# ---------------------------------------------------------------------------
# Template: architecture
# ---------------------------------------------------------------------------

def tmpl_architecture(args: argparse.Namespace) -> int:
    """Layered architecture diagram from a layer list."""
    layers = [l.strip() for l in args.layers.split(",") if l.strip()]
    lines = [
        f'digraph "architecture" {{',
        "  rankdir=TB;",
        '  node [fontname="Helvetica",fontsize=11,style=filled,fillcolor=lightblue];',
        '  edge [fontname="Helvetica",fontsize=9];',
        "",
    ]
    prev = None
    for i, layer in enumerate(layers):
        nid = f"layer{i}"
        lines.append(f'  {nid} [label="{_esc(layer)}",shape=box3d];')
        if prev is not None:
            lines.append(f'  {prev} -> {nid} [label="calls/uses",style=solid];')
        prev = nid
    lines.append("}")
    _write_dot("architecture", "\n".join(lines) + "\n", args.render)
    return 0


# ---------------------------------------------------------------------------
# Template: timeline
# ---------------------------------------------------------------------------

def tmpl_timeline(args: argparse.Namespace) -> int:
    """Ordered timeline of agent events."""
    events = [e.strip() for e in args.events.split(",") if e.strip()]
    lines = [
        'digraph "timeline" {',
        "  rankdir=LR;",
        '  node [fontname="Helvetica",fontsize=10,style=filled,fillcolor=lightyellow,shape=box];',
        '  edge [fontname="Helvetica",fontsize=8,color=gray40];',
        "",
    ]
    prev = None
    for i, ev in enumerate(events):
        label_parts = ev.split(":", 1)
        phase = label_parts[0] if len(label_parts) == 2 else ""
        label = label_parts[-1]
        nid = f"e{i}"
        color = {"start": "palegreen", "plan": "lightyellow", "code": "lightblue",
                 "test": "lavender", "done": "lightcoral"}.get(phase.lower(), "lightyellow")
        lines.append(f'  {nid} [label="{i+1}. {_esc(label)}",fillcolor="{color}"];')
        if prev is not None:
            lines.append(f'  {prev} -> {nid};')
        prev = nid
    lines.append("}")
    _write_dot("timeline", "\n".join(lines) + "\n", args.render)
    return 0


# ---------------------------------------------------------------------------
# CLI
# ---------------------------------------------------------------------------

def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description="Pre-built Graphviz diagram templates")
    ap.add_argument("--render", default="", choices=["svg", "png", "pdf", ""],
                    help="also render after generating")
    sub = ap.add_subparsers(dest="template", required=True)

    def add_render(parser: argparse.ArgumentParser) -> None:
        """Accept --render after the subcommand as shown in usage examples."""
        parser.add_argument(
            "--render",
            choices=["svg", "png", "pdf", ""],
            default=argparse.SUPPRESS,
            help="also render after generating",
        )

    p = sub.add_parser("skill-map")
    add_render(p)
    p.set_defaults(fn=tmpl_skill_map)

    p = sub.add_parser("trace")
    p.add_argument("--run", required=True)
    add_render(p)
    p.set_defaults(fn=tmpl_trace)

    p = sub.add_parser("dependency")
    p.add_argument("--node", required=True, help="node id or fuzzy name")
    p.add_argument("--hops", type=int, default=2)
    add_render(p)
    p.set_defaults(fn=tmpl_dependency)

    p = sub.add_parser("search-result")
    p.add_argument("--query", required=True)
    p.add_argument("--seeds", type=int, default=3)
    add_render(p)
    p.set_defaults(fn=tmpl_search_result)

    p = sub.add_parser("architecture")
    p.add_argument("--layers", required=True, help="comma-separated layer names")
    add_render(p)
    p.set_defaults(fn=tmpl_architecture)

    p = sub.add_parser("timeline")
    p.add_argument("--events", required=True,
                   help="comma-separated events: 'phase:description,...'")
    add_render(p)
    p.set_defaults(fn=tmpl_timeline)

    args = ap.parse_args(argv)
    return args.fn(args)


if __name__ == "__main__":
    raise SystemExit(main())
