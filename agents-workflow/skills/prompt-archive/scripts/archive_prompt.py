#!/usr/bin/env python3
"""Archive one user message verbatim per file and rebuild the prompt router."""

from __future__ import annotations

import argparse
import hashlib
import re
import subprocess
import sys
from datetime import datetime
from pathlib import Path

ENTRY_RE = re.compile(rb"^<!-- prompt: ", re.MULTILINE)
STAMP_RE = re.compile(rb"^<!-- prompt: ([^ ]+)", re.MULTILINE)
DATE_RE = re.compile(r"^\d{4}-\d{2}-\d{2}\.md$")
DATE_DIR_RE = re.compile(r"^\d{4}-\d{2}-\d{2}$")
TIME_FILE_RE = re.compile(r"^(\d{6})-[0-9a-f]{12}(?:-\d+)?\.md$")


def project_root(explicit: str) -> Path:
    if explicit:
        return Path(explicit).resolve()
    result = subprocess.run(
        ["git", "rev-parse", "--show-toplevel"],
        capture_output=True,
        text=True,
        check=False,
    )
    if result.returncode == 0 and result.stdout.strip():
        return Path(result.stdout.strip()).resolve()
    return Path(__file__).resolve().parents[4]


def read_prompt(input_path: str, use_stdin: bool) -> bytes:
    if use_stdin:
        return sys.stdin.buffer.read()
    path = Path(input_path)
    if not path.is_file():
        raise FileNotFoundError(f"Prompt input is not a file: {path}")
    return path.read_bytes()


def parse_timestamp(value: str) -> datetime:
    try:
        return datetime.fromisoformat(value)
    except ValueError as exc:
        raise ValueError(f"--timestamp must be ISO 8601: {value}") from exc


def append_prompt(prompts_dir: Path, body: bytes, day: str, timestamp: str) -> Path:
    try:
        body.decode("utf-8")
    except UnicodeDecodeError as exc:
        raise ValueError(f"Prompt input must be UTF-8: {exc}") from exc

    parsed = parse_timestamp(timestamp)
    time_part = parsed.strftime("%H%M%S")
    digest = hashlib.sha256(body).hexdigest()[:12]
    target_dir = prompts_dir / day
    target_dir.mkdir(parents=True, exist_ok=True)
    payload = body if body.endswith(b"\n") else body + b"\n"
    suffix = 1
    while True:
        name = f"{time_part}-{digest}.md" if suffix == 1 else f"{time_part}-{digest}-{suffix}.md"
        target = target_dir / name
        if not target.exists():
            target.write_bytes(payload)
            return target
        if target.read_bytes() == payload:
            return target
        suffix += 1


def format_time(value: str) -> str:
    if re.fullmatch(r"\d{6}", value):
        return f"{value[:2]}:{value[2:4]}:{value[4:]}"
    return value


def rebuild_router(prompts_dir: Path) -> Path:
    rows: list[tuple[str, str, int, str]] = []
    if prompts_dir.exists():
        for path in sorted(prompts_dir.iterdir()):
            if path.is_dir() and DATE_DIR_RE.fullmatch(path.name):
                files = [entry for entry in path.glob("*.md") if entry.is_file()]
                times = [
                    match.group(1)
                    for entry in files
                    if (match := TIME_FILE_RE.fullmatch(entry.name))
                ]
                rows.append(
                    (
                        path.name,
                        f"[{path.name}/]({path.name}/)",
                        len(files),
                        format_time(max(times)) if times else "",
                    )
                )
            elif path.is_file() and DATE_RE.fullmatch(path.name):
                content = path.read_bytes()
                stamps = [match.group(1).decode("utf-8") for match in STAMP_RE.finditer(content)]
                last = stamps[-1] if stamps else ""
                stamp_match = re.search(r"T(\d{2}:\d{2}:\d{2})", last)
                last = stamp_match.group(1) if stamp_match else last
                rows.append(
                    (
                        path.stem,
                        f"[{path.name}]({path.name})",
                        len(ENTRY_RE.findall(content)),
                        last,
                    )
                )

    rows.sort(key=lambda row: row[0], reverse=True)
    lines = [
        "# Prompt archive",
        "",
        "One file per user message; legacy daily files are frozen.",
        "",
        "| Date | Source | Prompts | Last updated |",
        "|---|---|---:|---|",
    ]
    lines.extend(f"| {day} | {source} | {count} | {stamp} |" for day, source, count, stamp in rows)
    router = prompts_dir / "ROUTER.md"
    router.write_text("\n".join(lines) + "\n", encoding="utf-8")
    return router


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    source = parser.add_mutually_exclusive_group(required=True)
    source.add_argument("--input", help="UTF-8 file containing exactly one user message")
    source.add_argument("--stdin", action="store_true", help="read exact message bytes from stdin")
    parser.add_argument("--project-root", default="", help="target project root")
    parser.add_argument("--date", default="", help="override local date for deterministic tests")
    parser.add_argument("--timestamp", default="", help="override ISO timestamp for tests")
    args = parser.parse_args(argv)

    now = datetime.now().astimezone()
    timestamp = args.timestamp or now.isoformat(timespec="seconds")
    try:
        day = args.date or parse_timestamp(timestamp).date().isoformat()
    except ValueError:
        parser.error(f"--timestamp must be ISO 8601: {timestamp}")
    if not re.fullmatch(r"\d{4}-\d{2}-\d{2}", day):
        parser.error("--date must use YYYY-MM-DD")

    try:
        body = read_prompt(args.input or "", args.stdin)
        target = append_prompt(project_root(args.project_root) / "prompts", body, day, timestamp)
        router = rebuild_router(target.parent.parent)
    except (OSError, ValueError) as exc:
        print(f"prompt archive failed: {exc}", file=sys.stderr)
        return 1

    print(f"Archived {len(body)} bytes -> {target}")
    print(f"Updated router -> {router}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
