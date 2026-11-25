#!/usr/bin/env python3
"""Knowledge graph core: typed node/edge model, JSON cache, bounded traversal, DOT export.

stdlib-only. Shared by graph_build.py, graph_query.py, graph_trace.py.

Node id convention: "<type>:<key>"  e.g. "spec:R-KG1", "skill:spec-workflow",
"file:maintenance/knowledge-graph/scripts/graph_core.py", "session:2026-06-03-...".
"""

from __future__ import annotations

import json
import re
from collections import defaultdict, deque
from dataclasses import dataclass, field
from datetime import UTC, datetime
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[4]
BUNDLE_ROOT = Path(__file__).resolve().parents[3]
CACHE_ROOT = REPO_ROOT / "agent-memory" / ".cache"
GRAPH_CACHE = CACHE_ROOT / "graph.json"
EXPORT_ROOT = REPO_ROOT / "agent-memory" / "exports" / "graph"
TRACE_ROOT = CACHE_ROOT / "trace"

# --- taxonomy -------------------------------------------------------------

# node type -> (graphviz shape, color)
NODE_STYLE: dict[str, tuple[str, str]] = {
    "session": ("folder", "gray40"),
    "context-topic": ("tab", "gray30"),
    "decision": ("diamond", "purple"),
    "finding": ("parallelogram", "purple4"),
    "spec": ("note", "navy"),
    "adr": ("note", "darkorange"),
    "doc": ("box", "black"),
    "file": ("box", "dimgray"),
    "symbol": ("ellipse", "slategray"),
    "skill": ("ellipse", "darkgreen"),
    "issue": ("box", "firebrick"),
    "task": ("box", "chocolate"),
    "knowledge": ("cylinder", "teal"),
    "project": ("box3d", "darkblue"),
    "module": ("component", "steelblue"),
    "entry-point": ("cds", "darkcyan"),
    "build-target": ("trapezium", "saddlebrown"),
    "ci": ("invtriangle", "dimgray"),
}

# edge type -> (default weight, graphviz style, color)
EDGE_STYLE: dict[str, tuple[float, str, str]] = {
    "references": (1.0, "solid", "gray50"),
    "implements": (3.0, "bold", "darkgreen"),
    "fixes": (3.0, "bold", "firebrick"),
    "logs": (2.0, "dashed", "chocolate"),
    "supersedes": (2.5, "bold", "darkorange"),
    "imports": (1.5, "dotted", "slategray"),
    "tagged": (0.6, "dotted", "gray70"),
    "co-occurs": (0.4, "dotted", "gray80"),
    "derived-from": (2.0, "dashed", "purple"),
    "combines-with": (2.5, "solid", "darkgreen"),
    "routes-from": (2.0, "solid", "teal"),
    "precedes": (2.0, "bold", "blue"),
    "gates": (1.5, "dashed", "blue"),
    "mentions": (0.8, "dotted", "gray60"),
}

NODE_TYPES = tuple(NODE_STYLE)
EDGE_TYPES = tuple(EDGE_STYLE)


def edge_weight(edge_type: str) -> float:
    return EDGE_STYLE.get(edge_type, (1.0, "solid", "gray50"))[0]


# --- text helpers (kept local so this module has no repo deps) ------------

_STOPWORDS = {
    "a", "an", "and", "are", "as", "at", "be", "by", "for", "from", "how", "if",
    "in", "into", "is", "it", "its", "of", "on", "or", "out", "that", "the",
    "their", "this", "to", "up", "use", "with",
}


def tokenize(value: str) -> list[str]:
    return re.findall(r"[a-z0-9_]+", value.lower())


def content_terms(value: str) -> list[str]:
    return [t for t in tokenize(value) if t not in _STOPWORDS and len(t) >= 2]


def normalize_ws(value: str) -> str:
    return re.sub(r"\s+", " ", value.strip())


def shorten(text: str, limit: int = 160) -> str:
    text = normalize_ws(text)
    return text if len(text) <= limit else text[: limit - 3].rstrip() + "..."


def now_iso() -> str:
    return datetime.now(UTC).isoformat(timespec="seconds").replace("+00:00", "Z")


def rel_path(path: Path) -> str:
    try:
        return str(path.relative_to(REPO_ROOT)).replace("\\", "/")
    except ValueError:
        return str(path).replace("\\", "/")


# --- model ----------------------------------------------------------------


@dataclass
class Node:
    id: str
    type: str
    label: str
    path: str | None = None
    text: str = ""  # searchable blob, not serialized verbatim in DOT
    attrs: dict = field(default_factory=dict)

    def to_dict(self) -> dict:
        d = {"id": self.id, "type": self.type, "label": self.label}
        if self.path:
            d["path"] = self.path
        if self.text:
            d["text"] = self.text
        if self.attrs:
            d["attrs"] = self.attrs
        return d

    @staticmethod
    def from_dict(d: dict) -> "Node":
        return Node(
            id=d["id"], type=d["type"], label=d.get("label", d["id"]),
            path=d.get("path"), text=d.get("text", ""), attrs=d.get("attrs", {}),
        )


@dataclass
class Edge:
    src: str
    dst: str
    type: str
    weight: float = 1.0
    attrs: dict = field(default_factory=dict)

    def key(self) -> tuple[str, str, str]:
        return (self.src, self.dst, self.type)

    def to_dict(self) -> dict:
        d = {"src": self.src, "dst": self.dst, "type": self.type}
        if self.weight != 1.0:
            d["weight"] = self.weight
        if self.attrs:
            d["attrs"] = self.attrs
        return d

    @staticmethod
    def from_dict(d: dict) -> "Edge":
        return Edge(
            src=d["src"], dst=d["dst"], type=d["type"],
            weight=d.get("weight", edge_weight(d["type"])), attrs=d.get("attrs", {}),
        )


class Graph:
    def __init__(self) -> None:
        self.nodes: dict[str, Node] = {}
        self._edges: dict[tuple[str, str, str], Edge] = {}
        self.out: dict[str, list[Edge]] = defaultdict(list)
        self.inc: dict[str, list[Edge]] = defaultdict(list)
        self.meta: dict = {}

    # -- mutation --
    def add_node(self, node: Node) -> Node:
        existing = self.nodes.get(node.id)
        if existing is None:
            self.nodes[node.id] = node
            return node
        # merge: keep richest label/path/text, union attrs
        if not existing.label or existing.label == existing.id:
            existing.label = node.label
        existing.path = existing.path or node.path
        if len(node.text) > len(existing.text):
            existing.text = node.text
        existing.attrs.update(node.attrs)
        return existing

    def ensure_node(self, node_id: str, ntype: str, label: str | None = None) -> Node:
        if node_id in self.nodes:
            return self.nodes[node_id]
        return self.add_node(Node(id=node_id, type=ntype, label=label or node_id))

    def add_edge(self, src: str, dst: str, etype: str, weight: float | None = None,
                 **attrs) -> Edge | None:
        if src == dst or src not in self.nodes or dst not in self.nodes:
            return None
        w = edge_weight(etype) if weight is None else weight
        key = (src, dst, etype)
        if key in self._edges:
            e = self._edges[key]
            e.weight = max(e.weight, w)
            e.attrs.update(attrs)
            return e
        e = Edge(src=src, dst=dst, type=etype, weight=w, attrs=dict(attrs))
        self._edges[key] = e
        self.out[src].append(e)
        self.inc[dst].append(e)
        return e

    @property
    def edges(self) -> list[Edge]:
        return list(self._edges.values())

    def incident(self, node_id: str, directed: bool = False) -> list[Edge]:
        if directed:
            return list(self.out.get(node_id, []))
        return list(self.out.get(node_id, [])) + list(self.inc.get(node_id, []))

    # -- serialization --
    def to_dict(self) -> dict:
        return {
            "generated_at": now_iso(),
            "node_count": len(self.nodes),
            "edge_count": len(self._edges),
            "meta": self.meta,
            "nodes": [n.to_dict() for n in self.nodes.values()],
            "edges": [e.to_dict() for e in self._edges.values()],
        }

    def save(self, path: Path = GRAPH_CACHE) -> Path:
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps(self.to_dict(), indent=2, ensure_ascii=True),
                        encoding="utf-8")
        return path

    @staticmethod
    def load(path: Path = GRAPH_CACHE) -> "Graph":
        g = Graph()
        if not path.exists():
            return g
        data = json.loads(path.read_text(encoding="utf-8"))
        g.meta = data.get("meta", {})
        for nd in data.get("nodes", []):
            g.add_node(Node.from_dict(nd))
        for ed in data.get("edges", []):
            g.add_edge(ed["src"], ed["dst"], ed["type"],
                       ed.get("weight"), **ed.get("attrs", {}))
        return g

    # -- traversal --
    def neighbors(self, start: str, hops: int = 1, top: int | None = None,
                  edge_types: set[str] | None = None,
                  node_types: set[str] | None = None) -> tuple[set[str], list[Edge]]:
        """Bounded BFS. Returns (visited node ids incl. start, edges traversed).

        `top` caps the number of newly discovered nodes per frontier layer (ranked by
        edge weight) to keep results small for the agent context budget.
        """
        visited = {start}
        frontier = [start]
        used: list[Edge] = []
        for _ in range(max(hops, 0)):
            scored: list[tuple[float, Edge, str]] = []
            for node_id in frontier:
                for e in self.incident(node_id):
                    if edge_types and e.type not in edge_types:
                        continue
                    other = e.dst if e.src == node_id else e.src
                    if node_types and self.nodes[other].type not in node_types:
                        continue
                    scored.append((e.weight, e, other))
            scored.sort(key=lambda t: t[0], reverse=True)
            next_frontier: list[str] = []
            added = 0
            for _w, e, other in scored:
                used.append(e)
                if other not in visited:
                    if top is not None and added >= top:
                        continue
                    visited.add(other)
                    next_frontier.append(other)
                    added += 1
            if not next_frontier:
                break
            frontier = next_frontier
        # only keep edges fully inside the visited set
        used = [e for e in used if e.src in visited and e.dst in visited]
        # dedupe
        seen: set[tuple[str, str, str]] = set()
        uniq = []
        for e in used:
            if e.key() not in seen:
                seen.add(e.key())
                uniq.append(e)
        return visited, uniq

    def bfs_path(self, src: str, dst: str,
                 edge_types: set[str] | None = None) -> list[Edge] | None:
        """Shortest undirected path src->dst as an ordered edge list, or None."""
        if src not in self.nodes or dst not in self.nodes:
            return None
        prev: dict[str, Edge] = {}
        seen = {src}
        q = deque([src])
        while q:
            cur = q.popleft()
            if cur == dst:
                break
            for e in self.incident(cur):
                if edge_types and e.type not in edge_types:
                    continue
                other = e.dst if e.src == cur else e.src
                if other not in seen:
                    seen.add(other)
                    prev[other] = e
                    q.append(other)
        if dst not in prev and src != dst:
            return None
        path: list[Edge] = []
        cur = dst
        while cur != src:
            e = prev[cur]
            path.append(e)
            cur = e.src if e.dst == cur else e.dst
        path.reverse()
        return path

    def degree_centrality(self) -> dict[str, float]:
        n = max(len(self.nodes) - 1, 1)
        return {nid: (len(self.out.get(nid, [])) + len(self.inc.get(nid, []))) / n
                for nid in self.nodes}

    def pagerank(self, damping: float = 0.85, iterations: int = 30) -> dict[str, float]:
        nodes = list(self.nodes)
        n = len(nodes)
        if n == 0:
            return {}
        rank = {nid: 1.0 / n for nid in nodes}
        out_w: dict[str, float] = {
            nid: sum(e.weight for e in self.out.get(nid, [])) for nid in nodes
        }
        for _ in range(iterations):
            new = {nid: (1.0 - damping) / n for nid in nodes}
            dangling = damping * sum(rank[nid] for nid in nodes if out_w[nid] == 0) / n
            for nid in nodes:
                new[nid] += dangling
            for nid in nodes:
                if out_w[nid] == 0:
                    continue
                share = damping * rank[nid] / out_w[nid]
                for e in self.out[nid]:
                    new[e.dst] += share * e.weight
            rank = new
        return rank

    # -- DOT export --
    def to_dot(self, node_ids: set[str] | None = None,
               edges: list[Edge] | None = None,
               highlight_nodes: set[str] | None = None,
               highlight_edges: set[tuple[str, str, str]] | None = None,
               rankdir: str = "LR", title: str = "knowledge-graph") -> str:
        node_ids = set(self.nodes) if node_ids is None else set(node_ids)
        edges = self.edges if edges is None else edges
        edges = [e for e in edges if e.src in node_ids and e.dst in node_ids]
        highlight_nodes = highlight_nodes or set()
        highlight_edges = highlight_edges or set()
        lines = [
            f'digraph "{_esc(title)}" {{',
            f"  rankdir={rankdir};",
            '  node [fontname="Helvetica",fontsize=10];',
            '  edge [fontname="Helvetica",fontsize=8];',
            "",
        ]
        for nid in sorted(node_ids):
            node = self.nodes[nid]
            shape, color = NODE_STYLE.get(node.type, ("box", "black"))
            attrs = [f'label="{_esc(shorten(node.label, 42))}"',
                     f"shape={shape}", f'color="{color}"']
            if nid in highlight_nodes:
                attrs += ['style="filled,bold"', 'fillcolor="khaki"', "penwidth=2"]
            lines.append(f'  "{_esc(nid)}" [{",".join(attrs)}];')
        lines.append("")
        for e in edges:
            _w, style, color = EDGE_STYLE.get(e.type, (1.0, "solid", "gray50"))
            attrs = [f'label="{_esc(e.type)}"', f"style={style}", f'color="{color}"']
            if e.key() in highlight_edges:
                attrs += ['color="red"', "penwidth=2.5"]
            lines.append(f'  "{_esc(e.src)}" -> "{_esc(e.dst)}" [{",".join(attrs)}];')
        lines.append("}")
        return "\n".join(lines) + "\n"


def _esc(value: str) -> str:
    return value.replace("\\", "\\\\").replace('"', '\\"')


def write_dot(content: str, name: str) -> Path:
    EXPORT_ROOT.mkdir(parents=True, exist_ok=True)
    out = EXPORT_ROOT / (name if name.endswith(".dot") else f"{name}.dot")
    out.write_text(content, encoding="utf-8")
    return out
