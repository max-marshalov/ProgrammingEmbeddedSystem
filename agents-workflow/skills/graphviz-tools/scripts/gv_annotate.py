#!/usr/bin/env python3
"""Annotate an existing .dot file: add title block, legend, timestamp, notes.

Usage:
  python gv_annotate.py file.dot --title "Session trace 2026-06-03"
  python gv_annotate.py file.dot --note "spec:R-KG1 was the pivot point"
  python gv_annotate.py file.dot --legend "ellipse=skill box=memory diamond=decision"
  python gv_annotate.py file.dot --timestamp --out annotated.dot
  python gv_annotate.py file.dot --title "..." --legend "..." --note "..." --render svg
"""

from __future__ import annotations

import argparse
import re
import sys
from datetime import UTC, datetime
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[3]
EXPORT_ROOT = REPO_ROOT / "agent-memory" / "exports" / "graph"


def _esc(v: str) -> str:
    return v.replace("\\", "\\\\").replace('"', '\\"')


def annotate(dot_content: str, title: str, note: str, legend: str,
             add_timestamp: bool) -> str:
    # find insertion point (just after the opening brace)
    header_lines: list[str] = []
    if title:
        header_lines.append(
            f'  labelloc="t"; label="{_esc(title)}"; fontsize=14; fontname="Helvetica-Bold";'
        )
    if add_timestamp:
        ts = datetime.now(UTC).isoformat(timespec="seconds").replace("+00:00", "Z")
        header_lines.append(
            f'  /* generated: {ts} */'
        )

    footer_lines: list[str] = []
    if note:
        footer_lines.append(
            f'  _note [label="{_esc(note)}",shape=note,style=filled,'
            f'fillcolor=lightyellow,fontsize=9,color=gray60];'
        )
    if legend:
        # legend: "shape=type shape=type ..."
        legend_items = []
        for item in legend.split():
            shape, _, ltype = item.partition("=")
            legend_items.append(f"{ltype}\\n({shape})")
        legend_text = "\\n".join(legend_items)
        footer_lines.append(
            f'  _legend [label="Legend\\n{_esc(legend_text)}",shape=box,'
            f'style=filled,fillcolor=lightyellow,fontsize=9,color=gray60];'
        )

    if not header_lines and not footer_lines:
        return dot_content

    # inject after first {
    m = re.search(r'\{', dot_content)
    if not m:
        return dot_content
    pos = m.end()
    insert_header = "\n" + "\n".join(header_lines) if header_lines else ""
    insert_footer = "\n" + "\n".join(footer_lines) if footer_lines else ""

    # inject footer before closing }
    last_brace = dot_content.rfind("}")
    if last_brace == -1:
        return dot_content
    return (
        dot_content[:pos]
        + insert_header
        + dot_content[pos:last_brace]
        + insert_footer
        + "\n}\n"
    )


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description="Annotate a .dot file with title/legend/note")
    ap.add_argument("input", help=".dot file to annotate")
    ap.add_argument("--title", default="")
    ap.add_argument("--note", default="", help="free-form note added as a note node")
    ap.add_argument("--legend", default="",
                    help="space-separated 'shape=type' pairs e.g. ellipse=skill box=session")
    ap.add_argument("--timestamp", action="store_true", help="embed generation timestamp")
    ap.add_argument("--out", default="", help="output .dot (default: input_annotated.dot)")
    ap.add_argument("--render", default="", choices=["svg", "png", "pdf", ""],
                    help="also render after annotating")
    args = ap.parse_args(argv)

    src = Path(args.input)
    if not src.exists():
        print(f"Not found: {src}", file=sys.stderr)
        return 1

    content = src.read_text(encoding="utf-8")
    annotated = annotate(content, args.title, args.note, args.legend, args.timestamp)

    out = Path(args.out) if args.out else src.with_stem(src.stem + "_annotated")
    out.write_text(annotated, encoding="utf-8")
    print(f"Annotated -> {out}")

    if args.render:
        sys.path.insert(0, str(Path(__file__).parent))
        from gv_render import render  # type: ignore
        rendered = render(out, args.render)
        print(f"Rendered -> {rendered}")

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
