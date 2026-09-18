#!/usr/bin/env python3
"""Query the knowledge graph: retrieve-and-expand search, traversal, routing, DOT export.

Subcommands:
  seed "<query>"            lexical entry points (ranked nodes)
  neighbors <node> [...]    bounded k-hop neighbourhood of a node
  related "<query>"         seed -> expand: the adjacent context for a topic/node
  path <a> <b>              shortest relationship path between two nodes
  central [--type T]        most central nodes (pagerank / degree)
  subgraph "<query>"        seed nodes + their ego graph, as one subgraph
  route "<intent>"          intent -> skill(s) + required combinations (skill graph)

Node arguments accept an exact id ("spec:R-KG1") or a fuzzy name resolved by lexical seed.
Add --dot to write a Graphviz file under agent-memory/exports/graph/.
"""

from __future__ import annotations

import argparse
import json

from graph_build import load_graph
from graph_core import Graph, rel_path, shorten, write_dot
from graph_extract import content_terms, lexical_score


def resolve(g: Graph, ref: str) -> str | None:
    if ref in g.nodes:
        return ref
    seeds = seed_nodes(g, ref, top=1)
    return seeds[0][0] if seeds else None


def seed_nodes(g: Graph, query: str, top: int, ntypes: set[str] | None = None):
    terms = content_terms(query)
    scored = []
    for nid, node in g.nodes.items():
        if ntypes and node.type not in ntypes:
            continue
        s = lexical_score(node, terms, query)
        if s > 0:
            scored.append((nid, s))
    scored.sort(key=lambda t: t[1], reverse=True)
    return scored[:top]


def _print_node(g: Graph, nid: str, extra: str = "") -> None:
    n = g.nodes[nid]
    loc = f"  ({n.path})" if n.path else ""
    print(f"- [{n.type}] {nid}{(' ' + extra) if extra else ''}")
    if n.label and n.label != nid.split(':', 1)[-1]:
        print(f"    {shorten(n.label, 90)}{loc}")
    elif loc:
        print(f"  {loc.strip()}")


def _dot_for(g: Graph, nodes: set[str], edges, name: str,
             hl_nodes=None, hl_edges=None, rankdir="LR") -> None:
    content = g.to_dot(node_ids=nodes, edges=edges, highlight_nodes=hl_nodes,
                       highlight_edges=hl_edges, rankdir=rankdir, title=name)
    out = write_dot(content, name)
    print(f"[dot] {rel_path(out)}  (render: dot -Tsvg {rel_path(out)} -O)")


# --- subcommands -----------------------------------------------------------
def cmd_seed(g: Graph, a) -> int:
    ntypes = set(a.type.split(",")) if a.type else None
    results = seed_nodes(g, a.query, a.top, ntypes)
    if a.json:
        print(json.dumps([{"id": n, "score": round(s, 2)} for n, s in results], indent=2))
        return 0
    if not results:
        print("No seed matches")
        return 1
    for nid, score in results:
        _print_node(g, nid, f"[score={score:.1f}]")
    return 0


def cmd_neighbors(g: Graph, a) -> int:
    start = resolve(g, a.node)
    if not start:
        print(f"Node not found: {a.node}")
        return 1
    etypes = set(a.edge_types.split(",")) if a.edge_types else None
    ntypes = set(a.node_types.split(",")) if a.node_types else None
    visited, edges = g.neighbors(start, hops=a.hops, top=a.top,
                                 edge_types=etypes, node_types=ntypes)
    print(f"# neighbours of {start} (hops={a.hops}, {len(visited)} nodes)")
    for nid in sorted(visited - {start}):
        rels = sorted({e.type for e in edges
                       if e.src == nid or e.dst == nid})
        _print_node(g, nid, f"<{','.join(rels)}>")
    if a.dot:
        _dot_for(g, visited, edges, f"neighbors-{_safe(start)}", hl_nodes={start})
    return 0


def cmd_related(g: Graph, a) -> int:
    seeds = seed_nodes(g, a.query, a.seeds)
    if not seeds:
        print("No seed matches")
        return 1
    all_nodes: set[str] = set()
    all_edges = []
    seed_ids = {nid for nid, _ in seeds}
    for nid, _ in seeds:
        v, e = g.neighbors(nid, hops=a.hops, top=a.top)
        all_nodes |= v
        all_edges += e
    print(f"# context related to '{a.query}'  (seeds: {', '.join(seed_ids)})")
    for nid in sorted(all_nodes - seed_ids):
        _print_node(g, nid)
    if a.dot:
        uniq = {e.key(): e for e in all_edges}.values()
        _dot_for(g, all_nodes, list(uniq), f"related-{_safe(a.query)}",
                 hl_nodes=seed_ids)
    return 0


def cmd_path(g: Graph, a) -> int:
    src, dst = resolve(g, a.a), resolve(g, a.b)
    if not src or not dst:
        print(f"Could not resolve: {a.a if not src else a.b}")
        return 1
    edges = g.bfs_path(src, dst)
    if edges is None:
        print(f"No path between {src} and {dst}")
        return 1
    print(f"# path {src} -> {dst}  ({len(edges)} hops)")
    cur = src
    _print_node(g, cur)
    for e in edges:
        nxt = e.dst if e.src == cur else e.src
        print(f"   --{e.type}-->")
        _print_node(g, nxt)
        cur = nxt
    if a.dot:
        nodes = {src} | {e.src for e in edges} | {e.dst for e in edges}
        _dot_for(g, nodes, edges, f"path-{_safe(src)}-{_safe(dst)}",
                 hl_nodes={src, dst}, hl_edges={e.key() for e in edges})
    return 0


def cmd_central(g: Graph, a) -> int:
    scores = g.pagerank() if a.metric == "pagerank" else g.degree_centrality()
    items = [(nid, s) for nid, s in scores.items()
             if not a.type or g.nodes[nid].type in a.type.split(",")]
    items.sort(key=lambda t: t[1], reverse=True)
    print(f"# most central nodes ({a.metric}{', type=' + a.type if a.type else ''})")
    for nid, s in items[: a.top]:
        _print_node(g, nid, f"[{s:.4f}]")
    return 0


def cmd_subgraph(g: Graph, a) -> int:
    seeds = seed_nodes(g, a.query, a.seeds)
    if not seeds:
        print("No seed matches")
        return 1
    nodes: set[str] = set()
    edges = []
    for nid, _ in seeds:
        v, e = g.neighbors(nid, hops=a.hops, top=a.top)
        nodes |= v
        edges += e
    name = f"subgraph-{_safe(a.query)}"
    print(f"# subgraph for '{a.query}': {len(nodes)} nodes, {len(edges)} edges")
    if a.dot:
        uniq = {e.key(): e for e in edges}.values()
        _dot_for(g, nodes, list(uniq), name, hl_nodes={n for n, _ in seeds})
    else:
        for nid in sorted(nodes):
            _print_node(g, nid)
    return 0


def cmd_route(g: Graph, a) -> int:
    # match intent against skill intents + description text
    terms = content_terms(a.intent)
    scored = []
    for nid, node in g.nodes.items():
        if not nid.startswith("skill:"):
            continue
        intents = " ".join(node.attrs.get("intents", [])).lower()
        s = lexical_score(node, terms, a.intent)
        s += sum(6.0 for t in terms if t in intents)
        if a.intent.lower() in intents:
            s += 25.0
        if s > 0:
            scored.append((nid, s))
    scored.sort(key=lambda t: t[1], reverse=True)
    if not scored:
        print("No skill matched the intent")
        return 1
    primary = [nid for nid, _ in scored[: a.top]]
    required: set[str] = set()
    for sid in primary:
        for e in g.out.get(sid, []):
            if e.type in ("combines-with", "precedes", "gates"):
                required.add(e.dst)
    print(f"# route for intent: '{a.intent}'")
    print("baseline: prompt-archive + agent-memory + context-management")
    print("primary:")
    for nid, s in scored[: a.top]:
        _print_node(g, nid, f"[{s:.1f}]")
    combo = sorted(required - set(primary))
    if combo:
        print("required/recommended with it:")
        for nid in combo:
            rels = sorted({e.type for e in g.out.get(primary[0], [])
                           if e.dst == nid} | {e.type for e in g.inc.get(nid, [])
                           if e.src in primary})
            _print_node(g, nid, f"<{','.join(rels)}>")
    if a.dot:
        nodes = set(primary) | required
        edges = [e for e in g.edges if e.src in nodes and e.dst in nodes
                 and e.type in ("combines-with", "precedes", "gates", "references")]
        _dot_for(g, nodes, edges, f"route-{_safe(a.intent)}", hl_nodes=set(primary))
    return 0


def _safe(value: str) -> str:
    import re
    return re.sub(r"[^a-z0-9]+", "-", value.lower()).strip("-")[:48] or "x"


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description="Query the knowledge graph")
    ap.add_argument("--corpora", default="")
    ap.add_argument("--no-cache", action="store_true")
    sub = ap.add_subparsers(dest="cmd", required=True)

    p = sub.add_parser("seed"); p.add_argument("query")
    p.add_argument("--top", type=int, default=8); p.add_argument("--type", default="")
    p.add_argument("--json", action="store_true"); p.set_defaults(fn=cmd_seed)

    p = sub.add_parser("neighbors"); p.add_argument("node")
    p.add_argument("--hops", type=int, default=1); p.add_argument("--top", type=int, default=8)
    p.add_argument("--edge-types", default=""); p.add_argument("--node-types", default="")
    p.add_argument("--dot", action="store_true"); p.set_defaults(fn=cmd_neighbors)

    p = sub.add_parser("related"); p.add_argument("query")
    p.add_argument("--hops", type=int, default=2); p.add_argument("--top", type=int, default=5)
    p.add_argument("--seeds", type=int, default=3)
    p.add_argument("--dot", action="store_true"); p.set_defaults(fn=cmd_related)

    p = sub.add_parser("path"); p.add_argument("a"); p.add_argument("b")
    p.add_argument("--dot", action="store_true"); p.set_defaults(fn=cmd_path)

    p = sub.add_parser("central"); p.add_argument("--type", default="")
    p.add_argument("--top", type=int, default=12)
    p.add_argument("--metric", choices=("pagerank", "degree"), default="pagerank")
    p.set_defaults(fn=cmd_central)

    p = sub.add_parser("subgraph"); p.add_argument("query")
    p.add_argument("--hops", type=int, default=1); p.add_argument("--top", type=int, default=6)
    p.add_argument("--seeds", type=int, default=2)
    p.add_argument("--dot", action="store_true"); p.set_defaults(fn=cmd_subgraph)

    p = sub.add_parser("route"); p.add_argument("intent")
    p.add_argument("--top", type=int, default=2)
    p.add_argument("--dot", action="store_true"); p.set_defaults(fn=cmd_route)

    args = ap.parse_args(argv)
    corpora = set(c.strip() for c in args.corpora.split(",") if c.strip()) or None
    g = load_graph(corpora, no_cache=args.no_cache)
    return args.fn(g, args)


if __name__ == "__main__":
    raise SystemExit(main())
