#!/usr/bin/env python3
"""Compose multiple .dot files into a single diagram with cluster subgraphs.

Each input .dot becomes a named cluster. Cross-graph edges can be specified with
--link "nodeA@fileA nodeB@fileB label". Useful for combining:
  - skill-map + trace diagram
  - multiple graph_query subgraphs (related + neighbors + path)
  - project graph + knowledge graph subgraph

Usage:
  python gv_compose.py a.dot b.dot --out composed.dot
  python gv_compose.py a.dot b.dot --link "skill:spec-workflow@a nodeX@b calls"
  python gv_compose.py *.dot --title "Agent reasoning overview"
  python gv_compose.py a.dot b.dot --out out.dot --render svg
"""

from __future__ import annotations

import argparse
import re
import subprocess
import sys
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[3]
EXPORT_ROOT = REPO_ROOT / "agent-memory" / "exports" / "graph"

# Graphviz DOT parser — minimal: extract node/edge statements inside a digraph
_RE_GRAPH_BODY = re.compile(
    r'(?:di)?graph\s+[^{]*\{(.*)\}', re.DOTALL)
_RE_STMT = re.compile(r'rankdir\s*=|label\s*=|fontname|fontsize|node\s+\[|edge\s+\[')


def _strip_header(dot_content: str) -> str:
    """Strip the outer graph{} wrapper, keep body statements."""
    m = _RE_GRAPH_BODY.search(dot_content)
    if not m:
        return dot_content
    body = m.group(1)
    # remove graph-level attrs that clash when composing
    filtered = [line for line in body.splitlines()
                if not _RE_STMT.match(line.strip())]
    return "\n".join(filtered)


def compose(inputs: list[Path], title: str, links: list[str],
            rankdir: str = "LR") -> str:
    lines = [
        f'digraph "{_esc(title)}" {{',
        f"  rankdir={rankdir};",
        '  compound=true;',
        '  node [fontname="Helvetica",fontsize=10];',
        '  edge [fontname="Helvetica",fontsize=8];',
        "",
    ]
    cluster_nodes: dict[str, str] = {}  # short_id -> full_id (for cross-links)

    for idx, path in enumerate(inputs):
        if not path.exists():
            print(f"Warning: {path} not found, skipping.", file=sys.stderr)
            continue
        body = _strip_header(path.read_text(encoding="utf-8"))
        cluster_id = f"cluster_{idx}"
        label = path.stem
        lines += [
            f"  subgraph {cluster_id} {{",
            f'    label="{_esc(label)}";',
            f'    style=rounded; color=gray70; fontsize=11;',
        ]
        for stmt in body.splitlines():
            lines.append("    " + stmt)
        lines.append("  }")
        # collect node ids for cross-linking
        for m in re.finditer(r'"([^"]+)"\s+\[', body):
            cluster_nodes[f"{m.group(1)}@{path.stem}"] = m.group(1)
            cluster_nodes[m.group(1)] = m.group(1)

    # cross-graph edges
    for link_spec in links:
        parts = link_spec.split()
        if len(parts) < 2:
            continue
        src_key, dst_key = parts[0], parts[1]
        label = " ".join(parts[2:]) or "link"
        src = cluster_nodes.get(src_key) or src_key
        dst = cluster_nodes.get(dst_key) or dst_key
        lines.append(f'  "{_esc(src)}" -> "{_esc(dst)}" '
                     f'[label="{_esc(label)}",style=dashed,color=red,penwidth=2];')

    lines.append("}")
    return "\n".join(lines) + "\n"


def _esc(v: str) -> str:
    return v.replace("\\", "\\\\").replace('"', '\\"')


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description="Compose multiple .dot files into one diagram")
    ap.add_argument("inputs", nargs="+", help=".dot files (wildcards ok with shell glob)")
    ap.add_argument("--out", default="composed.dot", help="output .dot file")
    ap.add_argument("--title", default="composed")
    ap.add_argument("--rankdir", default="LR", choices=["LR", "TB", "RL", "BT"])
    ap.add_argument("--link", nargs="*", default=[],
                    help="cross-edges: 'srcNode@fileA dstNode@fileB label'")
    ap.add_argument("--render", default="", choices=["svg", "png", "pdf", ""],
                    help="also render to this format after composing")
    args = ap.parse_args(argv)

    inputs = [Path(f) for f in args.inputs]
    content = compose(inputs, args.title, args.link, args.rankdir)

    out = Path(args.out)
    if not out.is_absolute() and str(EXPORT_ROOT).startswith(str(REPO_ROOT)):
        EXPORT_ROOT.mkdir(parents=True, exist_ok=True)
        out = EXPORT_ROOT / args.out if "/" not in args.out and "\\" not in args.out else out
    out.write_text(content, encoding="utf-8")
    print(f"Composed -> {out}")

    if args.render:
        from gv_render import render  # type: ignore
        rendered = render(out, args.render)
        print(f"Rendered -> {rendered}")

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
