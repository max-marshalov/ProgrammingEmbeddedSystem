#!/usr/bin/env python3
"""Append one user message verbatim to prompts/YYYY-MM-DD.md and rebuild its router."""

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


def append_prompt(prompts_dir: Path, body: bytes, day: str, timestamp: str) -> Path:
    try:
        body.decode("utf-8")
    except UnicodeDecodeError as exc:
        raise ValueError(f"Prompt input must be UTF-8: {exc}") from exc

    prompts_dir.mkdir(parents=True, exist_ok=True)
    target = prompts_dir / f"{day}.md"
    if not target.exists():
        target.write_bytes(f"# User prompts — {day}\n".encode())

    digest = hashlib.sha256(body).hexdigest()
    prefix = (
        f"\n<!-- prompt: {timestamp} bytes={len(body)} sha256={digest} -->\n"
    ).encode()
    suffix = b"" if body.endswith(b"\n") else b"\n"
    with target.open("ab") as stream:
        stream.write(prefix)
        stream.write(body)
        stream.write(suffix)
        stream.write(b"<!-- /prompt -->\n")
    return target


def rebuild_router(prompts_dir: Path) -> Path:
    rows: list[tuple[str, int, str]] = []
    for path in sorted(prompts_dir.glob("*.md"), reverse=True):
        if not DATE_RE.fullmatch(path.name):
            continue
        content = path.read_bytes()
        stamps = [m.decode("utf-8") for m in STAMP_RE.findall(content)]
        rows.append((path.stem, len(ENTRY_RE.findall(content)), stamps[-1] if stamps else ""))

    lines = [
        "# Prompt archive",
        "",
        "One file per local calendar day. Entries contain the user message verbatim;",
        "metadata comments and headings are outside the copied message.",
        "",
        "| Date | File | Prompts | Last updated |",
        "|---|---|---:|---|",
    ]
    lines.extend(
        f"| {day} | [{day}.md]({day}.md) | {count} | {stamp} |"
        for day, count, stamp in rows
    )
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
    day = args.date or now.date().isoformat()
    timestamp = args.timestamp or now.isoformat(timespec="seconds")
    if not re.fullmatch(r"\d{4}-\d{2}-\d{2}", day):
        parser.error("--date must use YYYY-MM-DD")

    try:
        body = read_prompt(args.input or "", args.stdin)
        target = append_prompt(project_root(args.project_root) / "prompts", body, day, timestamp)
        router = rebuild_router(target.parent)
    except (OSError, ValueError) as exc:
        print(f"prompt archive failed: {exc}", file=sys.stderr)
        return 1

    print(f"Archived {len(body)} bytes -> {target}")
    print(f"Updated router -> {router}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
