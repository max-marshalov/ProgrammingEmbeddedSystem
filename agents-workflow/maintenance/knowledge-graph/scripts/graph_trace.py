#!/usr/bin/env python3
"""Record an agent's reasoning/work as a sequence of graph events and render it to DOT.

This is the debug view of goal 4: while the agent works it logs which graph nodes it
visited/expanded, which skills it activated, and which FSM transitions it made; `render`
turns that log into a Graphviz diagram of the actual path taken (steps numbered, the
traversal highlighted).

Usage:
  python graph_trace.py record --run <id> --event visit       --node spec:R-KG1
  python graph_trace.py record --run <id> --event expand      --node spec:R-KG1 --to skill:spec-workflow
  python graph_trace.py record --run <id> --event activate     --node skill:spec-workflow --note "spec gate"
  python graph_trace.py record --run <id> --event fsm          --node issue:42 --to task:T-42
  python graph_trace.py record --run <id> --event decision     --node spec:R-KG1 --label "one-engine design"
  python graph_trace.py render --run <id> [--out trace-<id>]
  python graph_trace.py list
"""

from __future__ import annotations

import argparse
import json

from graph_core import TRACE_ROOT, now_iso, rel_path, write_dot

EVENT_STYLE = {           # event -> (node fillcolor, shape)
    "visit": ("lightblue", "box"),
    "expand": ("lightyellow", "box"),
    "activate": ("palegreen", "ellipse"),
    "fsm": ("mistyrose", "box"),
    "decision": ("khaki", "diamond"),
}
EDGE_KINDS = ("expand", "fsm")  # events that carry a --to and draw an edge


def _run_path(run: str):
    return TRACE_ROOT / f"{run}.jsonl"


def cmd_record(a) -> int:
    TRACE_ROOT.mkdir(parents=True, exist_ok=True)
    ev = {"ts": now_iso(), "event": a.event, "node": a.node,
          "to": a.to, "label": a.label, "note": a.note}
    with _run_path(a.run).open("a", encoding="utf-8") as fh:
        fh.write(json.dumps({k: v for k, v in ev.items() if v}) + "\n")
    print(f"recorded {a.event} {a.node}" + (f" -> {a.to}" if a.to else ""))
    return 0


def _load_events(run: str) -> list[dict]:
    path = _run_path(run)
    if not path.exists():
        return []
    return [json.loads(line) for line in path.read_text(encoding="utf-8").splitlines()
            if line.strip()]


def cmd_render(a) -> int:
    events = _load_events(a.run)
    if not events:
        print(f"No trace events for run '{a.run}'")
        return 1
    nodes: dict[str, dict] = {}
    order: dict[str, int] = {}
    edges: list[tuple[str, str, str, int]] = []
    step = 0
    for ev in events:
        step += 1
        for nid in (ev.get("node"), ev.get("to")):
            if nid and nid not in nodes:
                nodes[nid] = {"event": ev["event"], "label": ev.get("label", "")}
                order[nid] = step
        if ev.get("to") and ev["event"] in EDGE_KINDS:
            edges.append((ev["node"], ev["to"], ev["event"], step))

    lines = [f'digraph "trace-{_esc(a.run)}" {{', "  rankdir=LR;",
             '  node [fontname="Helvetica",fontsize=10,style=filled];',
             '  edge [fontname="Helvetica",fontsize=8];', ""]
    for nid, info in nodes.items():
        fill, shape = EVENT_STYLE.get(info["event"], ("white", "box"))
        label = info["label"] or nid
        lines.append(f'  "{_esc(nid)}" [label="{order[nid]}. {_esc(label)}",'
                     f'shape={shape},fillcolor="{fill}"];')
    lines.append("")
    for src, dst, kind, step in edges:
        color = "red" if kind == "fsm" else "navy"
        lines.append(f'  "{_esc(src)}" -> "{_esc(dst)}" '
                     f'[label="{step}:{kind}",color="{color}",penwidth=2];')
    # numbered sequence backbone (the order the agent actually moved)
    seq = list(nodes)
    for i in range(len(seq) - 1):
        lines.append(f'  "{_esc(seq[i])}" -> "{_esc(seq[i+1])}" '
                     f'[style=dotted,color=gray60,constraint=false];')
    lines.append("}")
    out = write_dot("\n".join(lines) + "\n", a.out or f"trace-{a.run}")
    print(f"[dot] {rel_path(out)}  ({len(nodes)} nodes, {len(events)} events)")
    print(f"render: dot -Tsvg {rel_path(out)} -O")
    return 0


def cmd_list(_a) -> int:
    if not TRACE_ROOT.exists():
        print("no traces")
        return 0
    for p in sorted(TRACE_ROOT.glob("*.jsonl")):
        print(f"- {p.stem}  ({len(_load_events(p.stem))} events)")
    return 0


def _esc(value: str) -> str:
    return value.replace("\\", "\\\\").replace('"', '\\"')


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description="Record/render agent reasoning traces as DOT")
    sub = ap.add_subparsers(dest="cmd", required=True)

    p = sub.add_parser("record")
    p.add_argument("--run", required=True)
    p.add_argument("--event", required=True, choices=tuple(EVENT_STYLE))
    p.add_argument("--node", required=True)
    p.add_argument("--to", default="")
    p.add_argument("--label", default="")
    p.add_argument("--note", default="")
    p.set_defaults(fn=cmd_record)

    p = sub.add_parser("render")
    p.add_argument("--run", required=True)
    p.add_argument("--out", default="")
    p.set_defaults(fn=cmd_render)

    p = sub.add_parser("list")
    p.set_defaults(fn=cmd_list)

    args = ap.parse_args(argv)
    return args.fn(args)


if __name__ == "__main__":
    raise SystemExit(main())
