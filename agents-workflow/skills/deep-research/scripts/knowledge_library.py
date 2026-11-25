#!/usr/bin/env python3
"""Local knowledge library: store, query, and browse deep-research findings.

The library lives at `knowledge-base/<topic>/` under the repo root. Every time
deep-research produces findings or source cards the agent can `store` them here.
Future research sessions query the library first (`local-search`) before going to
the web, turning repeated research into an accumulation of durable knowledge.

The library is also picked up by the `knowledge-graph` as the `knowledge` corpus
(see `graph_extract.py`), so graph traversal surfaces KB entries alongside memory,
specs, and code.

Usage:
  python knowledge_library.py store --topic "USB enumeration STM32" --finding "..." --source <url>
  python knowledge_library.py local-search "USB STM32"
  python knowledge_library.py list
  python knowledge_library.py show <topic-slug>
  python knowledge_library.py export-cards <topic-slug>   # print source-card markdown
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from datetime import UTC, datetime
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[4]
KB_ROOT = REPO_ROOT / "knowledge-base"
KB_INDEX = KB_ROOT / "INDEX.md"

STOPWORDS = {
    "a", "an", "and", "are", "as", "at", "be", "by", "for", "from", "how", "if",
    "in", "into", "is", "it", "its", "of", "on", "or", "out", "that", "the",
    "their", "this", "to", "up", "use", "with",
}

TRUST_EMOJIS = {"T1": "★★★", "T2": "★★☆", "T3": "★☆☆", "T4": "☆☆☆"}


def slugify(value: str) -> str:
    s = re.sub(r"[^a-z0-9]+", "-", value.lower()).strip("-")
    return s or "topic"


def now_date() -> str:
    return datetime.now(UTC).date().isoformat()


def now_iso() -> str:
    return datetime.now(UTC).isoformat(timespec="seconds").replace("+00:00", "Z")


def read(path: Path) -> str:
    return path.read_text(encoding="utf-8") if path.exists() else ""


def tokenize(text: str) -> list[str]:
    return [t for t in re.findall(r"[a-z0-9]+", text.lower())
            if t not in STOPWORDS and len(t) >= 3]


def score(topic_dir: Path, terms: list[str], query: str) -> float:
    body = " ".join(read(f) for f in topic_dir.glob("*.md")).lower()
    name = topic_dir.name.lower()
    s = sum(6.0 if t in name else 1.5 if t in body else 0.0 for t in terms)
    q = query.lower()
    if q in name:
        s += 20.0
    elif q in body:
        s += 6.0
    return s


# --------------------------------------------------------------------------
# Topic directory structure
#
#  knowledge-base/<slug>/
#    meta.json          – {title, created, updated, tags, source_count, finding_count}
#    findings.md        – bullet list of findings (appended; most recent first)
#    sources.md         – source-card table
#    notes.md           – free-form notes (optional)
# --------------------------------------------------------------------------

def topic_dir(slug: str) -> Path:
    return KB_ROOT / slug


def load_meta(slug: str) -> dict:
    path = topic_dir(slug) / "meta.json"
    if not path.exists():
        return {}
    return json.loads(path.read_text(encoding="utf-8"))


def save_meta(slug: str, meta: dict) -> None:
    path = topic_dir(slug) / "meta.json"
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(meta, indent=2, ensure_ascii=True), encoding="utf-8")


def ensure_topic(title: str) -> str:
    slug = slugify(title)
    d = topic_dir(slug)
    d.mkdir(parents=True, exist_ok=True)
    meta = load_meta(slug)
    if not meta:
        meta = {
            "title": title, "slug": slug,
            "created": now_iso(), "updated": now_iso(),
            "tags": [], "source_count": 0, "finding_count": 0,
        }
        save_meta(slug, meta)
        _init_files(d, title)
        _rebuild_index()
    return slug


def _init_files(d: Path, title: str) -> None:
    (d / "findings.md").write_text(f"# Findings: {title}\n\n", encoding="utf-8")
    (d / "sources.md").write_text(
        f"# Sources: {title}\n\n"
        "| # | Title | URL | Trust | Date | Used-for |\n"
        "|---|---|---|---|---|---|\n",
        encoding="utf-8",
    )


def append_finding(slug: str, finding: str, source_url: str | None, date: str) -> None:
    path = topic_dir(slug) / "findings.md"
    src_note = f" ([src]({source_url}))" if source_url else ""
    line = f"- **{date}**{src_note}: {finding.strip()}\n"
    with path.open("a", encoding="utf-8") as fh:
        fh.write(line)


def append_source(slug: str, title: str, url: str, trust: str,
                  used_for: str, date: str) -> None:
    path = topic_dir(slug) / "sources.md"
    meta = load_meta(slug)
    n = meta.get("source_count", 0) + 1
    trust_label = f"{TRUST_EMOJIS.get(trust, trust)} `{trust}`"
    row = f"| {n} | {title} | <{url}> | {trust_label} | {date} | {used_for} |\n"
    with path.open("a", encoding="utf-8") as fh:
        fh.write(row)
    meta["source_count"] = n
    meta["updated"] = now_iso()
    save_meta(slug, meta)


def _card_summary(path: Path) -> str:
    lines = read(path).splitlines()
    body: list[str] = []
    first_bullet = ""
    started = False
    for line in lines:
        stripped = line.strip()
        if not started:
            started = stripped.startswith("# ")
            continue
        if not stripped:
            continue
        if stripped.startswith(("-", "*")) and not first_bullet:
            first_bullet = stripped.lstrip("-* ").strip()
            continue
        if stripped.startswith(("|", ">", "**", "```")):
            continue
        body.append(stripped)
        if len(" ".join(body)) >= 80:
            break
    return (" ".join(body) or first_bullet)[:160]


def _index_lines() -> list[str]:
    rows = []
    if KB_ROOT.exists():
        for path in sorted(KB_ROOT.glob("*.md")):
            if path.name in {"README.md", "INDEX.md"}:
                continue
            title = next((line[2:].strip() for line in read(path).splitlines() if line.startswith("# ")), path.stem)
            title = title.replace("|", "\\|")
            updated = datetime.fromtimestamp(path.stat().st_mtime, UTC).date().isoformat()
            summary = _card_summary(path).replace("|", "\\|")
            rows.append(f"| [{title}]({path.name}) | card | {summary} | {updated} |")
        for d in sorted(KB_ROOT.iterdir()):
            if not d.is_dir() or d.name.startswith("."):
                continue
            meta = load_meta(d.name)
            title = meta.get("title", d.name).replace("|", "\\|")
            updated = meta.get("updated", "")[:10]
            fc = meta.get("finding_count", 0)
            sc = meta.get("source_count", 0)
            rows.append(f"| [{title}]({d.name}/findings.md) | topic | {fc} findings, {sc} sources | {updated} |")
    return [
        "# Knowledge Library Index",
        "",
        "| Entry | Type | Summary | Updated |",
        "|---|---|---|---|",
        *rows,
        "",
        "Query with `graph_query.py seed \"<topic>\" --type knowledge` or "
        "`python knowledge_library.py local-search \"<terms>\"`.",
    ]


def _rebuild_index() -> None:
    if not KB_ROOT.exists():
        return
    KB_INDEX.write_text("\n".join(_index_lines()) + "\n", encoding="utf-8")


# --------------------------------------------------------------------------
# Commands
# --------------------------------------------------------------------------

def cmd_store(a: argparse.Namespace) -> int:
    slug = ensure_topic(a.topic)
    meta = load_meta(slug)
    date = now_date()
    if a.finding:
        append_finding(slug, a.finding, a.source, date)
        meta["finding_count"] = meta.get("finding_count", 0) + 1
    if a.source:
        trust = a.trust or "T3"
        used_for = a.used_for or a.finding[:60] if a.finding else "general"
        src_title = a.source_title or a.source
        append_source(slug, src_title, a.source, trust, used_for, date)
    if a.tag:
        meta["tags"] = sorted(set(meta.get("tags", []) + a.tag))
    meta["updated"] = now_iso()
    save_meta(slug, meta)
    _rebuild_index()
    d = topic_dir(slug)
    print(f"Stored -> knowledge-base/{slug}/  (findings={meta['finding_count']} sources={meta['source_count']})")
    if a.dot:
        _render_topic_dot(slug, d, meta)
    return 0


def cmd_local_search(a: argparse.Namespace) -> int:
    if not KB_ROOT.exists():
        print("No local knowledge library yet.")
        return 0
    terms = tokenize(a.query)
    results = []
    for d in KB_ROOT.iterdir():
        if not d.is_dir() or d.name.startswith("."):
            continue
        s = score(d, terms, a.query)
        if s > 0:
            results.append((s, d.name))
    results.sort(reverse=True)
    if not results:
        print("No local knowledge matches. Use deep-research to gather and store findings.")
        return 0
    print(f"Local knowledge results for '{a.query}':")
    for s, slug in results[: a.top]:
        meta = load_meta(slug)
        title = meta.get("title", slug)
        fc = meta.get("finding_count", 0)
        sc = meta.get("source_count", 0)
        updated = meta.get("updated", "")[:10]
        print(f"  [{s:.0f}] {title}  ({fc} findings, {sc} sources, updated {updated})")
        print(f"        knowledge-base/{slug}/findings.md")
    return 0


def cmd_list(_a: argparse.Namespace) -> int:
    if not KB_ROOT.exists():
        print("No knowledge-base yet. Run `store` after a research session.")
        return 0
    for d in sorted(KB_ROOT.iterdir()):
        if not d.is_dir() or d.name.startswith("."):
            continue
        meta = load_meta(d.name)
        print(f"- {meta.get('title', d.name)}  [{d.name}]  "
              f"({meta.get('finding_count', 0)}f / {meta.get('source_count', 0)}s)")
    return 0


def cmd_show(a: argparse.Namespace) -> int:
    slug = a.slug
    d = topic_dir(slug)
    if not d.exists():
        # try fuzzy: find slug that starts with or contains the arg
        matches = [p.name for p in KB_ROOT.iterdir() if p.is_dir() and a.slug in p.name]
        if len(matches) == 1:
            slug = matches[0]
            d = topic_dir(slug)
        else:
            print(f"Topic '{a.slug}' not found. Known: {[p.name for p in KB_ROOT.iterdir() if p.is_dir()]}")
            return 1
    meta = load_meta(slug)
    print(f"# {meta.get('title', slug)}")
    print(f"Updated: {meta.get('updated', '')[:10]}  Findings: {meta.get('finding_count', 0)}  Sources: {meta.get('source_count', 0)}")
    print(f"Tags: {', '.join(meta.get('tags', []))}")
    print("\n## Recent findings")
    findings = read(d / "findings.md")
    lines = [l for l in findings.splitlines() if l.startswith("- ")]
    for line in lines[-10:]:
        print(line)
    return 0


def cmd_rebuild_index(a: argparse.Namespace) -> int:
    expected = "\n".join(_index_lines()) + "\n"
    if a.check:
        current = KB_INDEX.read_text(encoding="utf-8") if KB_INDEX.exists() else ""
        if current != expected:
            print(f"{KB_INDEX}: stale; run rebuild-index", file=sys.stderr)
            return 1
        print(f"{KB_INDEX}: ok")
        return 0
    _rebuild_index()
    print(f"Rebuilt {KB_INDEX}")
    return 0


def cmd_export_cards(a: argparse.Namespace) -> int:
    d = topic_dir(a.slug)
    if not d.exists():
        print(f"Topic '{a.slug}' not found.")
        return 1
    sources = read(d / "sources.md")
    findings = read(d / "findings.md")
    print(findings)
    print(sources)
    return 0


def _render_topic_dot(slug: str, d: Path, meta: dict) -> None:
    try:
        sys.path.insert(0, str(REPO_ROOT / "agents-workflow" / "maintenance" / "knowledge-graph" / "scripts"))
        from graph_core import write_dot  # type: ignore
        content = (
            f'digraph "kb-{slug}" {{\n'
            f'  rankdir=LR;\n'
            f'  node [fontname="Helvetica",fontsize=10];\n'
            f'  "knowledge:{slug}" [label="{meta.get("title", slug)}", shape=cylinder, color=teal];\n'
            f'  "findings:{slug}" [label="findings ({meta.get("finding_count",0)})", shape=note, color=navy];\n'
            f'  "sources:{slug}" [label="sources ({meta.get("source_count",0)})", shape=tab, color=darkorange];\n'
            f'  "knowledge:{slug}" -> "findings:{slug}" [label="contains"];\n'
            f'  "knowledge:{slug}" -> "sources:{slug}" [label="cited"];\n'
            f'}}\n'
        )
        out = write_dot(content, f"kb-{slug}")
        print(f"[dot] {out}")
    except ImportError:
        pass


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description="Local knowledge library manager")
    sub = ap.add_subparsers(dest="cmd", required=True)

    p = sub.add_parser("store", help="store a finding and/or source card")
    p.add_argument("--topic", required=True, help="research topic (human-readable title)")
    p.add_argument("--finding", default="", help="finding text to append")
    p.add_argument("--source", default="", help="source URL")
    p.add_argument("--source-title", default="", help="source title/name")
    p.add_argument("--trust", default="T3", choices=["T1", "T2", "T3", "T4"],
                   help="T1=official, T2=upstream, T3=community, T4=broad web")
    p.add_argument("--used-for", default="", help="why this source was consulted")
    p.add_argument("--tag", nargs="*", default=[], help="tags for this topic")
    p.add_argument("--dot", action="store_true", help="also emit a .dot for this topic node")
    p.set_defaults(fn=cmd_store)

    p = sub.add_parser("local-search", help="search the local knowledge library")
    p.add_argument("query")
    p.add_argument("--top", type=int, default=5)
    p.set_defaults(fn=cmd_local_search)

    p = sub.add_parser("list", help="list all knowledge topics")
    p.set_defaults(fn=cmd_list)

    p = sub.add_parser("rebuild-index", help="regenerate the local knowledge-base/INDEX.md")
    p.add_argument("--check", action="store_true", help="verify the index is up to date")
    p.set_defaults(fn=cmd_rebuild_index)

    p = sub.add_parser("show", help="show findings for a topic")
    p.add_argument("slug")
    p.set_defaults(fn=cmd_show)

    p = sub.add_parser("export-cards", help="print all source cards for a topic")
    p.add_argument("slug")
    p.set_defaults(fn=cmd_export_cards)

    args = ap.parse_args(argv)
    return args.fn(args)


if __name__ == "__main__":
    raise SystemExit(main())
