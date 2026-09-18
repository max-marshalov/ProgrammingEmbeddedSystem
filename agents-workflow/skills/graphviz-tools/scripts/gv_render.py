#!/usr/bin/env python3
"""Render Graphviz .dot files to SVG, PNG, or PDF.

Usage:
  python gv_render.py file.dot                  # -> file.svg (default)
  python gv_render.py file.dot --format png
  python gv_render.py file.dot --format svg --engine neato
  python gv_render.py *.dot --batch             # render all .dot in dir
  python gv_render.py --batch-dir exports/graph --format svg
  python gv_render.py file.dot --validate       # validate DOT syntax only
  python gv_render.py file.dot --open           # open after render (macOS/Windows/Linux)

Engines: dot (hierarchical), neato (spring), fdp (force-directed),
         sfdp (large graphs), circo (circular), twopi (radial), osage, patchwork.
"""

from __future__ import annotations

import argparse
import os
import platform
import shutil
import subprocess
import sys
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[3]
DEFAULT_ENGINE = "dot"
DEFAULT_FORMAT = "svg"
ENGINES = ["dot", "neato", "fdp", "sfdp", "circo", "twopi", "osage", "patchwork"]
FORMATS = [
    "svg", "svgz", "svg_inline", "png", "pdf", "eps",
    "canon", "plain", "plain-ext", "json", "json0", "dot_json",
    "xdot", "xdot_json",
]


def dot_bin(engine: str = DEFAULT_ENGINE) -> str:
    """Return the dot-family binary name and verify it's on PATH."""
    bin_name = engine
    if shutil.which(bin_name):
        return bin_name
    # common Windows install path
    win_path = r"C:\Program Files\Graphviz\bin"
    full = os.path.join(win_path, f"{bin_name}.exe")
    if os.path.isfile(full):
        return full
    raise FileNotFoundError(
        f"Graphviz '{bin_name}' not found on PATH. "
        "Install Graphviz: https://graphviz.org/download/"
    )


def render(dot_file: Path, fmt: str = DEFAULT_FORMAT,
           engine: str = DEFAULT_ENGINE,
           out_file: Path | None = None) -> Path:
    out = out_file or dot_file.with_suffix(f".{fmt}")
    cmd = [dot_bin(engine), f"-T{fmt}", str(dot_file), "-o", str(out)]
    result = subprocess.run(cmd, capture_output=True, text=True)
    if result.returncode != 0:
        raise RuntimeError(f"Graphviz error:\n{result.stderr}")
    return out


def validate(dot_file: Path, engine: str = DEFAULT_ENGINE) -> bool:
    """Return True if the .dot file is syntactically valid."""
    try:
        result = subprocess.run(
            [dot_bin(engine), "-Tcanon", str(dot_file)],
            capture_output=True, text=True
        )
        return result.returncode == 0
    except FileNotFoundError:
        return False


def open_file(path: Path) -> None:
    system = platform.system()
    if system == "Windows":
        os.startfile(str(path))
    elif system == "Darwin":
        subprocess.run(["open", str(path)])
    else:
        subprocess.run(["xdg-open", str(path)])


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description="Render .dot files with Graphviz")
    ap.add_argument("files", nargs="*", help=".dot file(s) to render")
    ap.add_argument("--format", "-T", default=DEFAULT_FORMAT, choices=FORMATS)
    ap.add_argument("--engine", "-K", default=DEFAULT_ENGINE, choices=ENGINES)
    ap.add_argument("--out", default="", help="output file (single-file mode only)")
    ap.add_argument("--batch", action="store_true",
                    help="treat each file arg as a glob; render all matches")
    ap.add_argument("--batch-dir", default="",
                    help="render all .dot files in this directory")
    ap.add_argument("--validate", action="store_true",
                    help="validate syntax only, do not render")
    ap.add_argument("--open", action="store_true", dest="open_after",
                    help="open output after rendering")
    args = ap.parse_args(argv)

    targets: list[Path] = []

    if args.batch_dir:
        d = Path(args.batch_dir)
        if not d.is_dir():
            print(f"Not a directory: {d}", file=sys.stderr)
            return 1
        targets = list(d.glob("*.dot"))
    else:
        for f in args.files:
            p = Path(f)
            if args.batch:
                targets += sorted(p.parent.glob(p.name) if "*" in p.name else [p])
            else:
                targets.append(p)

    if not targets:
        print("No .dot files specified or found.", file=sys.stderr)
        ap.print_help()
        return 1

    errors = 0
    for dot_file in targets:
        if not dot_file.exists():
            print(f"Not found: {dot_file}", file=sys.stderr)
            errors += 1
            continue
        if args.validate:
            ok = validate(dot_file, args.engine)
            print(f"{'OK ' if ok else 'BAD'} {dot_file}")
            if not ok:
                errors += 1
            continue
        try:
            out = Path(args.out) if args.out and len(targets) == 1 else None
            out_path = render(dot_file, args.format, args.engine, out)
            print(f"Rendered: {out_path}")
            if args.open_after:
                open_file(out_path)
        except (FileNotFoundError, RuntimeError) as exc:
            print(f"Error rendering {dot_file}: {exc}", file=sys.stderr)
            errors += 1

    return 0 if errors == 0 else 1


if __name__ == "__main__":
    raise SystemExit(main())
