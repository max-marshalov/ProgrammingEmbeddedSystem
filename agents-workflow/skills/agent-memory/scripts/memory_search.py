#!/usr/bin/env python3
"""Compatibility wrapper for memory corpus search."""

from __future__ import annotations

import sys

from repo_search import main as repo_search_main


def main() -> int:
    forwarded = ["--corpus", "memory"]
    if len(sys.argv) > 1 and sys.argv[1] == "index":
        forwarded = []
    if len(sys.argv) > 1 and sys.argv[1] in {"index", "recent", "show", "search"}:
        argv = [sys.argv[1], *forwarded, *sys.argv[2:]]
    else:
        argv = [*sys.argv[1:]]
    return repo_search_main(argv)


if __name__ == "__main__":
    raise SystemExit(main())
