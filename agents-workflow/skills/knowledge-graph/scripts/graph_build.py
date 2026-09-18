#!/usr/bin/env python3
"""Build / refresh the knowledge graph cache and regenerate graph projections.

Usage:
  python graph_build.py                      # build all corpora, write cache, print stats
  python graph_build.py --corpora memory,skills
  python graph_build.py --no-code            # skip the (costliest) code corpus
  python graph_build.py --stats              # show node/edge type counts
  python graph_build.py --dot [--out g.dot]  # export the whole graph to DOT
  python graph_build.py --emit-router        # regenerate skills/ROUTER.md from the graph
  python graph_build.py --emit-spec-index    # regenerate the specs/spec.md index table
"""

from __future__ import annotations

import argparse
from collections import Counter
from pathlib import Path

from graph_core import GRAPH_CACHE, REPO_ROOT, Graph, rel_path, write_dot
from graph_extract import (
    ADRS_ROOT, AGENTS_PATH, CONTEXT_ROOT, CORPORA, DOCS_ROOT, KB_ROOT,
    ROUTER_PATH, SESSIONS_ROOT, SKILLS_ROOT, SPECS_ROOT, build_graph,
)

ROUTER_ROOTS = {
    "memory": [SESSIONS_ROOT], "context": [CONTEXT_ROOT], "specs": [SPECS_ROOT],
    "adr": [ADRS_ROOT], "docs": [DOCS_ROOT], "skills": [SKILLS_ROOT],
    "knowledge": [KB_ROOT],
    "code": [REPO_ROOT / "skills", REPO_ROOT / "src"],
}


def _source_mtime(corpora: set[str]) -> float:
    latest = 0.0
    roots = [AGENTS_PATH, ROUTER_PATH]
    for c in corpora:
        roots += ROUTER_ROOTS.get(c, [])
    for root in roots:
        if not root.exists():
            continue
        if root.is_file():
            latest = max(latest, root.stat().st_mtime)
            continue
        for p in root.rglob("*"):
            if p.is_file() and ".cache" not in p.parts:
                latest = max(latest, p.stat().st_mtime)
    return latest


def load_graph(corpora: set[str] | None = None, no_cache: bool = False) -> Graph:
    """Load the cached graph if fresh, else rebuild and cache it."""
    corpora = set(CORPORA) if corpora is None else corpora
    if not no_cache and GRAPH_CACHE.exists():
        if GRAPH_CACHE.stat().st_mtime >= _source_mtime(corpora):
            g = Graph.load(GRAPH_CACHE)
            if set(g.meta.get("corpora", [])) >= corpora:
                return g
    g = build_graph(corpora)
    g.save(GRAPH_CACHE)
    return g


# --- projections -----------------------------------------------------------
def emit_router(g: Graph) -> str:
    skills = sorted(n for n in g.nodes if n.startswith("skill:"))
    intent_rows: list[tuple[str, str]] = []
    seen = set()
    for sid in skills:
        for intent in g.nodes[sid].attrs.get("intents", []):
            key = (intent, sid)
            if key not in seen:
                seen.add(key)
                intent_rows.append((intent, sid.split(":", 1)[1]))
    lines = [
        "# Skills Router (Fast Path)",
        "",
        "> GENERATED from the knowledge graph by "
        "`python skills/knowledge-graph/scripts/graph_build.py --emit-router`.",
        "> Do not edit by hand; edit the source tables in `AGENTS.md` / skill frontmatter "
        "and regenerate.",
        "",
        "## Baseline",
        "Always include `agent-memory` + `context-management`.",
        "",
        "## Primary Intent -> Skill",
        "| Intent | Primary skill |",
        "|---|---|",
    ]
    for intent, skill in sorted(intent_rows):
        lines.append(f"| {intent} | `{skill}` |")
    lines += ["", "## Recommended Combinations"]
    combos = _combination_clusters(g)
    for members in combos:
        lines.append("- " + " + ".join(f"`{m}`" for m in members))
    lines += [
        "",
        "## Tool-Heavy Skills",
        "- `knowledge-graph`: `python skills/knowledge-graph/scripts/graph_query.py ...`",
        "- `deep-research`: `python skills/deep-research/scripts/deep_research.py ...`",
        "- `git-workflow`: `git ...`, `gh ...`",
        "",
    ]
    return "\n".join(lines)


def _combination_clusters(g: Graph) -> list[list[str]]:
    clusters: list[set[str]] = []
    for sid in g.nodes:
        if not sid.startswith("skill:"):
            continue
        partners = {e.dst for e in g.out.get(sid, []) if e.type == "combines-with"}
        if partners:
            clusters.append({sid} | partners)
    # merge overlapping clusters
    merged: list[set[str]] = []
    for c in clusters:
        for m in merged:
            if m & c:
                m |= c
                break
        else:
            merged.append(set(c))
    out = sorted(({s.split(":", 1)[1] for s in m} for m in merged), key=lambda s: -len(s))
    return [sorted(s) for s in out][:8]


def emit_spec_index(g: Graph) -> str:
    rows = []
    for nid in sorted(n for n in g.nodes if n.startswith("spec:")):
        node = g.nodes[nid]
        spec_id = nid.split(":", 1)[1]
        link = Path(node.path).name if node.path else ""
        rows.append(f"| {spec_id} | [{node.label}]({link}) | {_spec_blurb(node.text)} |")
    lines = [
        "<!-- GENERATED index block: graph_build.py --emit-spec-index -->",
        "| ID | Spec | Description |",
        "|---|---|---|",
        *rows,
    ]
    return "\n".join(lines)


def _spec_blurb(text: str) -> str:
    """Clean one-line description: prefer the Problem Statement opening sentence."""
    after = text.split("Problem Statement", 1)
    body = after[1] if len(after) == 2 else text
    return body.strip(" .#")[:120].strip()


def cmd_stats(g: Graph) -> None:
    ntypes = Counter(n.type for n in g.nodes.values())
    etypes = Counter(e.type for e in g.edges)
    print(f"nodes={len(g.nodes)} edges={len(g.edges)} corpora={g.meta.get('corpora')}")
    print("node types:", ", ".join(f"{k}={v}" for k, v in ntypes.most_common()))
    print("edge types:", ", ".join(f"{k}={v}" for k, v in etypes.most_common()))


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description="Build/refresh the knowledge graph")
    ap.add_argument("--corpora", default="", help="comma list; default all")
    ap.add_argument("--no-code", action="store_true")
    ap.add_argument("--no-cache", action="store_true")
    ap.add_argument("--stats", action="store_true")
    ap.add_argument("--dot", action="store_true")
    ap.add_argument("--out", default="graph")
    ap.add_argument("--emit-router", action="store_true")
    ap.add_argument("--emit-spec-index", action="store_true")
    ap.add_argument("--force", action="store_true",
                    help="with --emit-router, overwrite ROUTER.md instead of the sidecar")
    args = ap.parse_args(argv)

    corpora = set(c.strip() for c in args.corpora.split(",") if c.strip()) or set(CORPORA)
    if args.no_code:
        corpora.discard("code")
    g = build_graph(corpora)
    g.save(GRAPH_CACHE)

    if args.stats:
        cmd_stats(g)
    if args.dot:
        out = write_dot(g.to_dot(title="repo-knowledge-graph"), args.out)
        print(f"Wrote {rel_path(out)}")
    if args.emit_router:
        target = ROUTER_PATH if args.force else ROUTER_PATH.with_name("ROUTER.generated.md")
        target.write_text(emit_router(g) + "\n", encoding="utf-8")
        note = "" if args.force else "  (sidecar projection; use --force to replace ROUTER.md)"
        print(f"Wrote {rel_path(target)}{note}")
    if args.emit_spec_index:
        print(emit_spec_index(g))
    if not any([args.stats, args.dot, args.emit_router, args.emit_spec_index]):
        cmd_stats(g)
        print(f"Cache: {rel_path(GRAPH_CACHE)}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
