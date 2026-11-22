#!/usr/bin/env python3
"""Indexed search for agent memory, specs, and docs."""

from __future__ import annotations

import argparse
import json
import re
import sys
from collections import Counter
from datetime import UTC, datetime
from pathlib import Path
from typing import Iterable


REPO_ROOT = Path(__file__).resolve().parents[4]
MEMORY_ROOT = REPO_ROOT / "agent-memory"
SESSIONS_ROOT = MEMORY_ROOT / "sessions"
DOCS_ROOT = REPO_ROOT / "docs"
SPECS_ROOT = REPO_ROOT / "specs"
CACHE_ROOT = MEMORY_ROOT / ".cache"
EXPORT_ROOT = MEMORY_ROOT / "exports"
MEMORY_INDEX_PATH = SESSIONS_ROOT / "INDEX.md"
LATEST_PATH = MEMORY_ROOT / "LATEST.md"
TAGS_PATH = SESSIONS_ROOT / "TAGS.md"
SESSION_FILES = ("context.md", "summary.md", "spec-analysis.md", "reasoning.md")
CORPUS_CHOICES = ("memory", "specs", "docs", "all")

STOPWORDS = {
    "a", "an", "and", "are", "as", "at", "be", "by", "for", "from", "how", "if",
    "in", "into", "is", "it", "its", "of", "on", "or", "out", "that", "the", "their",
    "this", "to", "up", "use", "with", "task", "tasks", "session", "sessions", "spec",
    "specs", "docs", "doc", "agent", "memory", "work", "update", "file", "files", "repo",
    "code", "firmware", "desktop", "implement", "implementation", "using", "used", "current",
    "new", "add", "added", "write", "wrote", "workflow", "status", "summary", "context",
    "reasoning", "analysis", "path", "paths", "project", "simpleusbkey", "skill", "skills",
    "must", "should", "can", "will", "not", "only", "still", "done", "pending", "completed",
}


def read_text(path: Path) -> str:
    if not path.exists():
        return ""
    return path.read_text(encoding="utf-8")


def normalize_whitespace(value: str) -> str:
    return re.sub(r"\s+", " ", value.strip())


def tokenize(value: str) -> list[str]:
    return re.findall(r"[a-z0-9_]+", value.lower())


def slugify(value: str) -> str:
    lowered = value.lower()
    lowered = re.sub(r"[^a-z0-9]+", "-", lowered)
    lowered = re.sub(r"-+", "-", lowered).strip("-")
    return lowered or "item"


def shorten(text: str, limit: int = 160) -> str:
    text = normalize_whitespace(text)
    if len(text) <= limit:
        return text
    return text[: limit - 3].rstrip() + "..."


def extract_section(text: str, title: str) -> str:
    pattern = rf"^##\s+{re.escape(title)}\s*$\n(.*?)(?=^##\s+|\Z)"
    match = re.search(pattern, text, re.MULTILINE | re.DOTALL)
    if not match:
        return ""
    return normalize_whitespace(match.group(1))


def extract_first_heading(text: str) -> str:
    match = re.search(r"^#\s+(.+)$", text, re.MULTILINE)
    return normalize_whitespace(match.group(1)) if match else ""


def extract_intro(text: str) -> str:
    stripped = re.sub(r"^#+\s+.+$", "", text, flags=re.MULTILINE)
    paragraphs = [normalize_whitespace(part) for part in re.split(r"\n\s*\n", stripped) if normalize_whitespace(part)]
    return paragraphs[0] if paragraphs else ""


def parse_memory_index_purposes() -> dict[str, str]:
    purposes: dict[str, str] = {}
    text = read_text(MEMORY_INDEX_PATH)
    for line in text.splitlines():
        cells = [c.strip().replace("\\|", "|") for c in re.split(r"(?<!\\)\|", line)]
        if len(cells) < 5:
            continue
        session_match = re.search(r"`([^`]+)`", cells[2])
        if session_match:
            purposes[session_match.group(1)] = cells[4]
    return purposes


def parse_tags() -> dict[str, list[str]]:
    tags_by_session: dict[str, list[str]] = {}
    text = read_text(TAGS_PATH)
    for line in text.splitlines():
        parts = [part.strip() for part in line.split("|")]
        if len(parts) < 4:
            continue
        session_match = re.search(r"`([^`]+)`", parts[1])
        if not session_match:
            continue
        session = session_match.group(1)
        raw_tags = re.findall(r"`([^`]+)`", parts[3])
        if raw_tags:
            tags_by_session[session] = raw_tags
    return tags_by_session


def gather_source_paths(corpus: str) -> list[Path]:
    paths: list[Path] = []
    if corpus in ("memory", "all"):
        paths.extend([MEMORY_INDEX_PATH, LATEST_PATH, TAGS_PATH])
        for session_dir in sorted(SESSIONS_ROOT.iterdir() if SESSIONS_ROOT.exists() else []):
            if session_dir.is_dir():
                for file_name in SESSION_FILES:
                    path = session_dir / file_name
                    if path.exists():
                        paths.append(path)
    if corpus in ("specs", "all") and SPECS_ROOT.exists():
        paths.extend(sorted(SPECS_ROOT.glob("**/*.md")))
    if corpus in ("docs", "all") and DOCS_ROOT.exists():
        paths.extend(sorted(DOCS_ROOT.glob("**/*.md")))
    return paths


def cache_path_for(corpus: str) -> Path:
    return CACHE_ROOT / f"{corpus}-index.json"


def split_session_name(name: str) -> tuple[str, str]:
    parts = name.split("-", 3)
    if len(parts) >= 4:
        return ("-".join(parts[:3]), parts[3])
    return ("", name)


def derive_tags_from_text(text: str, limit: int = 8) -> list[str]:
    counts = Counter(token for token in tokenize(text) if len(token) >= 4 and token not in STOPWORDS and not token.isdigit())
    return [token for token, _ in counts.most_common(limit)]


def relative_path(path: Path) -> str:
    return str(path.relative_to(REPO_ROOT)).replace("\\", "/")


def build_memory_records() -> list[dict]:
    purposes = parse_memory_index_purposes()
    existing_tags = parse_tags()
    records: list[dict] = []

    for session_dir in sorted(SESSIONS_ROOT.iterdir() if SESSIONS_ROOT.exists() else []):
        if not session_dir.is_dir():
            continue
        texts = {name: read_text(session_dir / name) for name in SESSION_FILES}
        date, slug = split_session_name(session_dir.name)
        task = extract_section(texts["context.md"], "Task")
        status = extract_section(texts["summary.md"], "Status")
        current_state = extract_section(texts["summary.md"], "Current State")
        purpose = (
            purposes.get(session_dir.name, "")
            or extract_intro(texts["summary.md"])
            or extract_section(texts["context.md"], "Task")
        )
        tag_source = " ".join([session_dir.name, purpose, task, current_state, texts["summary.md"], texts["context.md"]])
        tags = existing_tags.get(session_dir.name, derive_tags_from_text(tag_source))
        all_text = normalize_whitespace(
            "\n".join([
                session_dir.name,
                purpose,
                task,
                status,
                current_state,
                " ".join(tags),
                texts["summary.md"],
                texts["context.md"],
                texts["spec-analysis.md"],
                texts["reasoning.md"],
            ])
        )
        mtime = max(((session_dir / name).stat().st_mtime for name in SESSION_FILES if (session_dir / name).exists()), default=0.0)
        records.append({
            "corpus": "memory",
            "id": session_dir.name,
            "name": session_dir.name,
            "date": date,
            "slug": slug,
            "path": relative_path(session_dir),
            "title": session_dir.name,
            "purpose": purpose,
            "status": status,
            "task": task,
            "current_state": current_state,
            "summary": normalize_whitespace(texts["summary.md"]),
            "body": all_text,
            "tags": tags,
            "mtime": mtime,
        })
    return records


def build_markdown_records(root: Path, corpus: str) -> list[dict]:
    records: list[dict] = []
    if not root.exists():
        return records
    for path in sorted(root.glob("**/*.md")):
        text = read_text(path)
        title = extract_first_heading(text) or path.stem.replace("-", " ")
        summary = ""
        purpose = ""
        task = ""
        status = ""
        current_state = ""
        if corpus == "specs":
            purpose = extract_section(text, "Problem Statement")
            summary = extract_section(text, "Goals") or purpose or extract_intro(text)
            task = extract_section(text, "Repo Context")
            current_state = extract_section(text, "Acceptance Criteria")
        else:
            purpose = extract_intro(text)
            summary = extract_section(text, "Summary") or purpose or extract_section(text, "Goals")
            task = extract_section(text, "Task") or extract_section(text, "Problem Statement")
            current_state = extract_section(text, "Current State") or extract_section(text, "Acceptance Criteria")
        tags = derive_tags_from_text(" ".join([title, purpose, summary, task, current_state, text]))
        records.append({
            "corpus": corpus,
            "id": relative_path(path),
            "name": path.name,
            "date": path.stem[:10] if re.match(r"\d{4}-\d{2}-\d{2}", path.stem) else "",
            "slug": slugify(path.stem),
            "path": relative_path(path),
            "title": title,
            "purpose": purpose,
            "status": status,
            "task": task,
            "current_state": current_state,
            "summary": summary,
            "body": normalize_whitespace("\n".join([title, purpose, summary, task, current_state, text])),
            "tags": tags,
            "mtime": path.stat().st_mtime,
        })
    return records


def build_index(corpus: str) -> dict:
    records: list[dict] = []
    if corpus in ("memory", "all"):
        records.extend(build_memory_records())
    if corpus in ("specs", "all"):
        records.extend(build_markdown_records(SPECS_ROOT, "specs"))
    if corpus in ("docs", "all"):
        records.extend(build_markdown_records(DOCS_ROOT, "docs"))
    return {
        "generated_at": datetime.now(UTC).isoformat(timespec="seconds").replace("+00:00", "Z"),
        "corpus": corpus,
        "record_count": len(records),
        "records": records,
    }


def cache_is_fresh(corpus: str, cache_path: Path) -> bool:
    if not cache_path.exists():
        return False
    cache_mtime = cache_path.stat().st_mtime
    for path in gather_source_paths(corpus):
        if path.exists() and path.stat().st_mtime > cache_mtime:
            return False
    return True


def write_cache(index_data: dict, cache_path: Path) -> None:
    cache_path.parent.mkdir(parents=True, exist_ok=True)
    cache_path.write_text(json.dumps(index_data, indent=2, ensure_ascii=True), encoding="utf-8")


def load_index(corpus: str, use_cache: bool = True) -> dict:
    cpath = cache_path_for(corpus)
    if use_cache and cache_is_fresh(corpus, cpath):
        return json.loads(cpath.read_text(encoding="utf-8"))
    data = build_index(corpus)
    if use_cache:
        write_cache(data, cpath)
    return data


def sorted_records(index_data: dict) -> list[dict]:
    return sorted(index_data["records"], key=lambda r: (r.get("date", ""), r.get("name", "")), reverse=True)


def score_record(record: dict, query: str, position: int, total: int) -> tuple[float, list[str]]:
    query_text = normalize_whitespace(query.lower())
    terms = tokenize(query_text)
    if not terms:
        return (0.0, [])
    fields = {
        "name": record.get("name", "").lower(),
        "slug": record.get("slug", "").lower(),
        "title": record.get("title", "").lower(),
        "purpose": record.get("purpose", "").lower(),
        "task": record.get("task", "").lower(),
        "status": record.get("status", "").lower(),
        "current_state": record.get("current_state", "").lower(),
        "summary": record.get("summary", "").lower(),
        "tags": " ".join(record.get("tags", [])).lower(),
        "body": record.get("body", "").lower(),
    }
    weights = {
        "name": 20.0,
        "slug": 18.0,
        "title": 18.0,
        "purpose": 16.0,
        "task": 13.0,
        "status": 7.0,
        "current_state": 8.0,
        "summary": 10.0,
        "tags": 12.0,
        "body": 2.0,
    }
    score = 0.0
    reasons: list[str] = []
    coverage = 0
    for term in terms:
        matched = [field for field, value in fields.items() if term in value]
        if matched:
            coverage += 1
            for field in matched:
                score += weights[field]
    for field, label, bonus in (
        ("name", "name phrase", 75.0),
        ("slug", "slug phrase", 70.0),
        ("title", "title phrase", 60.0),
        ("purpose", "purpose phrase", 50.0),
        ("summary", "summary phrase", 40.0),
        ("body", "text phrase", 20.0),
    ):
        if query_text and query_text in fields[field]:
            score += bonus
            reasons.append(label)
            break
    if coverage == len(terms):
        score += 25.0
        reasons.append("all terms")
    if total > 0:
        recency_bonus = max(0.0, 12.0 * (1.0 - (position / max(total - 1, 1))))
        score += recency_bonus
        if recency_bonus >= 9.0:
            reasons.append("recent")
    return (score, reasons)


def find_record(records: list[dict], wanted: str) -> dict | None:
    wanted = wanted.lower()
    for record in records:
        if record["id"].lower() == wanted or record["slug"].lower() == wanted or record["name"].lower() == wanted:
            return record
    return None


def print_result(item: dict) -> None:
    record = item["record"]
    reasons = ", ".join(item["reasons"]) if item["reasons"] else "keyword match"
    preview = record.get("purpose") or record.get("summary") or record.get("task") or record.get("current_state") or record.get("body", "")
    print(f"- [{record['corpus']}] {record['name']} [score={item['score']}; {reasons}]")
    print(f"  Path: {record['path']}")
    if record.get("title") and record["title"] != record["name"]:
        print(f"  Title: {shorten(record['title'], 100)}")
    if record.get("status"):
        print(f"  Status: {shorten(record['status'], 90)}")
    if record.get("tags"):
        print(f"  Tags: {', '.join(record['tags'][:8])}")
    print(f"  Preview: {shorten(preview, 180)}")


def cmd_index(args: argparse.Namespace) -> int:
    data = build_index(args.corpus)
    if args.write_cache:
        write_cache(data, cache_path_for(args.corpus))
    if args.json:
        print(json.dumps(data, indent=2, ensure_ascii=True))
    else:
        print(f"Indexed {data['record_count']} records for corpus={args.corpus}")
        print(f"Cache: {cache_path_for(args.corpus).relative_to(REPO_ROOT).as_posix()}")
    return 0


def cmd_recent(args: argparse.Namespace) -> int:
    data = load_index(args.corpus, use_cache=not args.no_cache)
    records = sorted_records(data)[: args.top]
    if args.json:
        print(json.dumps(records, indent=2, ensure_ascii=True))
        return 0
    for record in records:
        preview = str(record.get("purpose") or record.get("summary") or record.get("task") or record.get("status") or "")
        print(f"- [{record['corpus']}] {record['name']}: {shorten(preview)}")
    return 0


def cmd_show(args: argparse.Namespace) -> int:
    data = load_index(args.corpus, use_cache=not args.no_cache)
    record = find_record(data["records"], args.item)
    if record is None:
        print(f"Item not found: {args.item}", file=sys.stderr)
        return 1
    if args.json:
        print(json.dumps(record, indent=2, ensure_ascii=True))
        return 0
    print(f"Corpus: {record['corpus']}")
    print(f"Name: {record['name']}")
    print(f"Path: {record['path']}")
    if record.get("title"):
        print(f"Title: {record['title']}")
    if record.get("purpose"):
        print(f"Purpose: {shorten(record['purpose'], 220)}")
    if record.get("summary"):
        print(f"Summary: {shorten(record['summary'], 220)}")
    if record.get("task"):
        print(f"Task/Context: {shorten(record['task'], 220)}")
    if record.get("current_state"):
        print(f"Current State: {shorten(record['current_state'], 220)}")
    if record.get("tags"):
        print(f"Tags: {', '.join(record['tags'])}")
    return 0


def perform_search(corpus: str, query: str, top: int, use_cache: bool) -> list[dict]:
    data = load_index(corpus, use_cache=use_cache)
    records = sorted_records(data)
    scored = []
    for position, record in enumerate(records):
        score, reasons = score_record(record, query, position, len(records))
        if score > 0:
            scored.append({"score": round(score, 2), "reasons": reasons, "record": record})
    scored.sort(key=lambda item: (item["score"], item["record"].get("date", ""), item["record"]["name"]), reverse=True)
    return scored[:top]


def cmd_search(args: argparse.Namespace) -> int:
    results = perform_search(args.corpus, args.query, args.top, use_cache=not args.no_cache)
    if args.json:
        print(json.dumps(results, indent=2, ensure_ascii=True))
        return 0
    if not results:
        print("No matching items found")
        return 1
    for item in results:
        print_result(item)
    return 0


def cmd_tui(args: argparse.Namespace) -> int:
    corpus = args.corpus
    query = args.query or ""
    print(f"Repo Search TUI (corpus={corpus})")
    print("Enter a query, a result number to show details, or 'q' to quit.")
    while True:
        if not query:
            try:
                query = input("query> ").strip()
            except EOFError:
                print()
                return 0
        if query.lower() in {"q", "quit", "exit"}:
            return 0
        if not query:
            continue
        results = perform_search(corpus, query, args.top, use_cache=not args.no_cache)
        if not results:
            print("No matches")
            query = ""
            continue
        for idx, item in enumerate(results, start=1):
            record = item["record"]
            preview = record.get("purpose") or record.get("summary") or record.get("task") or record.get("current_state") or ""
            print(f"{idx}. [{record['corpus']}] {record['name']} :: {shorten(preview, 110)}")
        try:
            choice = input("select number, new query, or q> ").strip()
        except EOFError:
            print()
            return 0
        if choice.lower() in {"q", "quit", "exit"}:
            return 0
        if choice.isdigit():
            index = int(choice) - 1
            if 0 <= index < len(results):
                record = results[index]["record"]
                print()
                print(f"Corpus: {record['corpus']}")
                print(f"Name: {record['name']}")
                print(f"Path: {record['path']}")
                print(f"Title: {record['title']}")
                if record.get("purpose"):
                    print(f"Purpose: {shorten(record['purpose'], 220)}")
                if record.get("summary"):
                    print(f"Summary: {shorten(record['summary'], 220)}")
                if record.get("task"):
                    print(f"Task/Context: {shorten(record['task'], 220)}")
                if record.get("current_state"):
                    print(f"Current State: {shorten(record['current_state'], 220)}")
                if record.get("tags"):
                    print(f"Tags: {', '.join(record['tags'])}")
                print()
                query = ""
                continue
        query = choice
    return 0


def cmd_tag_sessions(args: argparse.Namespace) -> int:
    records = build_memory_records()
    lines = [
        "# Session Tags",
        "",
        "Auto-generated tags for agent-memory sessions.",
        "",
        "| Session | Status | Tags |",
        "| --- | --- | --- |",
    ]
    for record in sorted(records, key=lambda r: (r.get("date", ""), r["name"]), reverse=True):
        tags = " ".join(f"`{tag}`" for tag in record.get("tags", []))
        status = shorten(record.get("status", ""), 60)
        lines.append(f"| `{record['name']}` | {status} | {tags} |")
    content = "\n".join(lines) + "\n"
    if args.write:
        TAGS_PATH.write_text(content, encoding="utf-8")
        print(f"Wrote {relative_path(TAGS_PATH)}")
    else:
        print(content, end="")
    return 0


def cmd_export_resume_pack(args: argparse.Namespace) -> int:
    session_dir = SESSIONS_ROOT / args.session
    if not session_dir.exists() or not session_dir.is_dir():
        print(f"Session not found: {args.session}", file=sys.stderr)
        return 1
    texts = {name: read_text(session_dir / name) for name in SESSION_FILES}
    tags = parse_tags().get(args.session, derive_tags_from_text(" ".join(texts.values())))
    EXPORT_ROOT.mkdir(parents=True, exist_ok=True)
    output_path = EXPORT_ROOT / f"{args.session}-resume-pack.md"
    content = "\n".join([
        f"# Resume Pack: {args.session}",
        "",
        f"Source: `{relative_path(session_dir)}`",
        f"Tags: {', '.join(f'`{tag}`' for tag in tags)}",
        "",
        "## Fast Resume",
        f"- Task: {extract_section(texts['context.md'], 'Task')}",
        f"- Status: {extract_section(texts['summary.md'], 'Status')}",
        f"- Current State: {extract_section(texts['summary.md'], 'Current State')}",
        f"- Acceptance Criteria: {extract_section(texts['spec-analysis.md'], 'Acceptance Criteria')}",
        "",
        "## Context",
        texts["context.md"],
        "",
        "## Summary",
        texts["summary.md"],
        "",
        "## Spec Analysis",
        texts["spec-analysis.md"],
        "",
        "## Reasoning",
        texts["reasoning.md"],
        "",
    ])
    output_path.write_text(content, encoding="utf-8")
    print(f"Wrote {relative_path(output_path)}")
    return 0


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(description="Indexed search for memory/specs/docs")
    subparsers = parser.add_subparsers(dest="command", required=True)

    def add_common(parser_obj: argparse.ArgumentParser, include_query: bool = False, include_item: bool = False) -> None:
        parser_obj.add_argument("--corpus", choices=CORPUS_CHOICES, default="memory")
        parser_obj.add_argument("--no-cache", action="store_true")
        if include_query:
            parser_obj.add_argument("query")
            parser_obj.add_argument("--top", type=int, default=8)
        if include_item:
            parser_obj.add_argument("item")
        parser_obj.add_argument("--json", action="store_true")

    p = subparsers.add_parser("index", help="build index for one corpus")
    p.add_argument("--corpus", choices=CORPUS_CHOICES, default="memory")
    p.add_argument("--write-cache", action="store_true")
    p.add_argument("--json", action="store_true")
    p.set_defaults(func=cmd_index)

    p = subparsers.add_parser("recent", help="list recent items")
    p.add_argument("--corpus", choices=CORPUS_CHOICES, default="memory")
    p.add_argument("--top", type=int, default=10)
    p.add_argument("--json", action="store_true")
    p.add_argument("--no-cache", action="store_true")
    p.set_defaults(func=cmd_recent)

    p = subparsers.add_parser("show", help="show one item")
    add_common(p, include_item=True)
    p.set_defaults(func=cmd_show)

    p = subparsers.add_parser("search", help="search corpus items")
    add_common(p, include_query=True)
    p.set_defaults(func=cmd_search)

    p = subparsers.add_parser("tui", help="simple interactive search")
    p.add_argument("query", nargs="?", default="")
    p.add_argument("--corpus", choices=CORPUS_CHOICES, default="all")
    p.add_argument("--top", type=int, default=8)
    p.add_argument("--no-cache", action="store_true")
    p.set_defaults(func=cmd_tui)

    p = subparsers.add_parser("tag-sessions", help="generate tags for memory sessions")
    p.add_argument("--write", action="store_true")
    p.set_defaults(func=cmd_tag_sessions)

    p = subparsers.add_parser("export-resume-pack", help="export one memory session resume pack")
    p.add_argument("session")
    p.set_defaults(func=cmd_export_resume_pack)

    return parser


def main(argv: Iterable[str] | None = None) -> int:
    parser = build_parser()
    args = parser.parse_args(list(argv) if argv is not None else None)
    return args.func(args)


if __name__ == "__main__":
    raise SystemExit(main())
