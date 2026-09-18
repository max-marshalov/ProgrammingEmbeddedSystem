#!/usr/bin/env python3
"""Scan an existing project directory and build a navigation graph.

Detects project type (Java/Gradle/Maven, Python, C/C++/CMake, Node.js, Go, Rust),
maps entry points, modules/packages, build targets, CI pipelines, configs, and test suites
into a typed graph. Writes:
  - PROJECT_GRAPH.md  — human-readable nav map for agents and developers
  - project-graph.dot — Graphviz diagram of the project execution graph
  - adds project: nodes to the knowledge-graph cache (optional --merge-kg)

Usage:
  python project_scan.py [TARGET_DIR]           # scan TARGET_DIR (default: repo root)
  python project_scan.py --out-dir <dir>        # write outputs here (default: TARGET_DIR)
  python project_scan.py --merge-kg             # also update the knowledge-graph cache
  python project_scan.py --dot-only             # only (re)generate the .dot, don't rebuild md
  python project_scan.py --stats                # print scan summary
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from collections import defaultdict
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[3]

# --- node taxonomy (extended from graph_core) ---
NODE_TYPES = {
    "project":      ("box3d",      "darkblue"),
    "module":       ("component",  "steelblue"),
    "entry-point":  ("cds",        "darkcyan"),
    "build-target": ("trapezium",  "saddlebrown"),
    "ci":           ("invtriangle","dimgray"),
    "config":       ("note",       "gray40"),
    "test-suite":   ("folder",     "purple"),
    "dependency":   ("ellipse",    "gray60"),
    "script":       ("box",        "slategray"),
}

EDGE_STYLE = {
    "contains":    ("bold",    "steelblue"),
    "depends-on":  ("dashed",  "gray50"),
    "builds":      ("solid",   "saddlebrown"),
    "tests":       ("dotted",  "purple"),
    "configures":  ("dashed",  "gray40"),
    "runs":        ("solid",   "darkcyan"),
    "triggers":    ("bold",    "firebrick"),
}

SKIP_DIRS = {
    ".git", ".github", ".vscode", ".idea", "__pycache__", "node_modules",
    ".gradle", ".m2", "target", "build", "dist", "out", ".cache",
    "agent-memory", "knowledge-base", ".agents", "skills",
}

MAX_DEPTH = 6
MAX_FILES = 2000


# =========================================================================
# Detectors
# =========================================================================

class Project:
    def __init__(self, root: Path) -> None:
        self.root = root
        self.name = root.name
        self.types: list[str] = []
        self.nodes: dict[str, dict] = {}   # id -> {type, label, path, attrs}
        self.edges: list[tuple[str, str, str]] = []  # src, dst, type
        self.files_seen = 0

    def add_node(self, nid: str, ntype: str, label: str, path: str, **attrs) -> str:
        if nid not in self.nodes:
            self.nodes[nid] = {"type": ntype, "label": label, "path": path, "attrs": attrs}
        return nid

    def add_edge(self, src: str, dst: str, etype: str) -> None:
        if src != dst and src in self.nodes and dst in self.nodes:
            self.edges.append((src, dst, etype))

    def root_id(self) -> str:
        return f"project:{self.name}"


def _rp(root: Path, path: Path) -> str:
    try:
        return str(path.relative_to(root)).replace("\\", "/")
    except ValueError:
        return str(path).replace("\\", "/")


def _exists(*paths: Path) -> Path | None:
    for p in paths:
        if p.exists():
            return p
    return None


def _read(path: Path) -> str:
    try:
        return path.read_text(encoding="utf-8", errors="replace")
    except OSError:
        return ""


def _glob_depth(root: Path, pattern: str, max_depth: int = MAX_DEPTH) -> list[Path]:
    results = []
    for p in root.rglob(pattern):
        try:
            rel = p.relative_to(root)
        except ValueError:
            continue
        if len(rel.parts) > max_depth:
            continue
        if any(part in SKIP_DIRS for part in rel.parts):
            continue
        results.append(p)
    return results


# --- Java / Maven / Gradle -------------------------------------------------

def detect_java(p: Project) -> None:
    root = p.root
    has_gradle = _exists(root / "build.gradle", root / "build.gradle.kts",
                          root / "settings.gradle", root / "settings.gradle.kts")
    has_maven = _exists(root / "pom.xml")
    if not has_gradle and not has_maven:
        return
    p.types.append("java")
    rid = p.root_id()

    if has_gradle:
        p.types.append("gradle")
        gid = p.add_node("build:gradle", "build-target", "Gradle build",
                          _rp(root, has_gradle))
        p.add_edge(rid, gid, "builds")
        _scan_gradle_tasks(p, rid)
    if has_maven:
        p.types.append("maven")
        mid = p.add_node("build:maven", "build-target", "Maven build",
                          _rp(root, has_maven))
        p.add_edge(rid, mid, "builds")

    # Source roots
    for src_root in _glob_depth(root, "src/main/java", 3):
        _scan_java_sources(p, src_root)
    for test_root in _glob_depth(root, "src/test/java", 3):
        tid = p.add_node(f"test:{_rp(root, test_root)}", "test-suite",
                          "Tests", _rp(root, test_root))
        p.add_edge(rid, tid, "tests")

    # Submodules (gradle multi-project or Maven modules)
    for sub in _glob_depth(root, "settings.gradle", 2):
        for line in _read(sub).splitlines():
            m = re.search(r"include\s+['\"]([^'\"]+)['\"]", line)
            if m:
                subname = m.group(1).strip(":")
                sub_path = root / subname
                if sub_path.is_dir():
                    sid = p.add_node(f"module:{subname}", "module", subname,
                                      _rp(root, sub_path))
                    p.add_edge(rid, sid, "contains")


def _scan_gradle_tasks(p: Project, parent_id: str) -> None:
    for bf in _glob_depth(p.root, "build.gradle*", 3):
        text = _read(bf)
        for m in re.finditer(r"^task\s+(\w+)", text, re.MULTILINE):
            task = m.group(1)
            tid = p.add_node(f"task:{task}", "build-target", f"task:{task}",
                              _rp(p.root, bf))
            p.add_edge(parent_id, tid, "builds")


def _scan_java_sources(p: Project, src_root: Path) -> None:
    for jf in src_root.rglob("*.java"):
        if any(part in SKIP_DIRS for part in jf.parts):
            continue
        text = _read(jf)
        pkg = re.search(r"^\s*package\s+([\w.]+)", text, re.MULTILINE)
        pkg_name = pkg.group(1) if pkg else "default"
        mid = p.add_node(f"module:{pkg_name}", "module", pkg_name,
                          _rp(p.root, src_root))
        p.add_edge(p.root_id(), mid, "contains")
        # main entry point
        if re.search(r"public\s+static\s+void\s+main\s*\(", text):
            cls = re.search(r"(?:public\s+)?(?:class|interface)\s+(\w+)", text)
            label = cls.group(1) if cls else jf.stem
            eid = p.add_node(f"entry:{label}", "entry-point", f"{pkg_name}.{label}",
                              _rp(p.root, jf))
            p.add_edge(mid, eid, "runs")


# --- Python ----------------------------------------------------------------

def detect_python(p: Project) -> None:
    root = p.root
    markers = [
        root / "setup.py", root / "setup.cfg", root / "pyproject.toml",
        root / "requirements.txt", root / "Pipfile",
    ]
    if not any(m.exists() for m in markers) and not list(root.glob("*.py")):
        return
    p.types.append("python")
    rid = p.root_id()

    # packages
    for init in _glob_depth(root, "__init__.py", 4):
        pkg = init.parent
        pid = p.add_node(f"module:{_rp(root, pkg)}", "module", pkg.name,
                          _rp(root, pkg))
        p.add_edge(rid, pid, "contains")

    # entry points / scripts
    for py in root.glob("*.py"):
        text = _read(py)
        if 'if __name__' in text or re.search(r"^def main\b", text, re.MULTILINE):
            eid = p.add_node(f"entry:{py.stem}", "entry-point", py.name,
                              _rp(root, py))
            p.add_edge(rid, eid, "runs")

    # console_scripts in pyproject.toml / setup.cfg
    for cfg in (root / "pyproject.toml", root / "setup.cfg"):
        if not cfg.exists():
            continue
        for m in re.finditer(r"(\w[\w-]*)?\s*=\s*[\w.]+:[\w.]+", _read(cfg)):
            eid = p.add_node(f"entry:script:{m.group(0)[:40]}", "entry-point",
                              m.group(0)[:40], _rp(root, cfg))
            p.add_edge(rid, eid, "runs")

    # requirements
    for req in (root / "requirements.txt", root / "requirements-dev.txt"):
        if req.exists():
            for line in _read(req).splitlines():
                line = line.strip()
                if line and not line.startswith("#"):
                    pkg = re.split(r"[><=!;]", line)[0].strip()
                    if pkg:
                        did = p.add_node(f"dep:{pkg}", "dependency", pkg,
                                          _rp(root, req))
                        p.add_edge(rid, did, "depends-on")

    # tests
    for td in ("tests", "test"):
        if (root / td).is_dir():
            tid = p.add_node(f"test:{td}", "test-suite", td, td)
            p.add_edge(rid, tid, "tests")


# --- CMake / C / C++ -------------------------------------------------------

def detect_cmake(p: Project) -> None:
    root = p.root
    if not _exists(root / "CMakeLists.txt"):
        return
    p.types.append("cmake")
    p.types.append("c/c++")
    rid = p.root_id()
    bid = p.add_node("build:cmake", "build-target", "CMake build",
                      "CMakeLists.txt")
    p.add_edge(rid, bid, "builds")

    for cml in _glob_depth(root, "CMakeLists.txt", 4):
        text = _read(cml)
        for m in re.finditer(r"add_executable\s*\(\s*(\w+)", text):
            eid = p.add_node(f"entry:{m.group(1)}", "entry-point", m.group(1),
                              _rp(root, cml))
            p.add_edge(rid, eid, "runs")
        for m in re.finditer(r"add_library\s*\(\s*(\w+)", text):
            lid = p.add_node(f"module:{m.group(1)}", "module", m.group(1),
                              _rp(root, cml))
            p.add_edge(rid, lid, "contains")
        for m in re.finditer(r"target_link_libraries\s*\(\s*\w+[^)]*?(\w+)\s*\)", text):
            dep = m.group(1)
            if dep not in ("PUBLIC", "PRIVATE", "INTERFACE"):
                did = p.add_node(f"dep:{dep}", "dependency", dep, _rp(root, cml))
                p.add_edge(rid, did, "depends-on")


# --- Node.js ---------------------------------------------------------------

def detect_nodejs(p: Project) -> None:
    root = p.root
    pkg_json = root / "package.json"
    if not pkg_json.exists():
        return
    p.types.append("nodejs")
    rid = p.root_id()
    bid = p.add_node("build:npm", "build-target", "npm/node", "package.json")
    p.add_edge(rid, bid, "builds")
    try:
        pkg = json.loads(_read(pkg_json))
    except Exception:
        return
    for script_name in pkg.get("scripts", {}):
        sid = p.add_node(f"script:{script_name}", "script", f"npm run {script_name}",
                          "package.json")
        p.add_edge(bid, sid, "runs")
    main = pkg.get("main") or pkg.get("module")
    if main:
        eid = p.add_node(f"entry:{main}", "entry-point", main, main)
        p.add_edge(rid, eid, "runs")
    for dep in list(pkg.get("dependencies", {}))[:20]:
        did = p.add_node(f"dep:{dep}", "dependency", dep, "package.json")
        p.add_edge(rid, did, "depends-on")


# --- Go -------------------------------------------------------------------

def detect_go(p: Project) -> None:
    root = p.root
    if not _exists(root / "go.mod"):
        return
    p.types.append("go")
    rid = p.root_id()
    mod_text = _read(root / "go.mod")
    m = re.search(r"^module\s+(\S+)", mod_text, re.MULTILINE)
    if m:
        p.nodes[rid]["attrs"]["module"] = m.group(1)
    for main_go in _glob_depth(root, "main.go", 4):
        eid = p.add_node(f"entry:{_rp(root, main_go.parent)}", "entry-point",
                          _rp(root, main_go.parent), _rp(root, main_go))
        p.add_edge(rid, eid, "runs")
    for line in mod_text.splitlines():
        m = re.match(r"\s+(\S+)\s+v[\d.]+", line)
        if m:
            dep = m.group(1).split("/")[-1]
            did = p.add_node(f"dep:{dep}", "dependency", dep, "go.mod")
            p.add_edge(rid, did, "depends-on")


# --- Rust -----------------------------------------------------------------

def detect_rust(p: Project) -> None:
    root = p.root
    if not _exists(root / "Cargo.toml"):
        return
    p.types.append("rust")
    rid = p.root_id()
    bid = p.add_node("build:cargo", "build-target", "Cargo build", "Cargo.toml")
    p.add_edge(rid, bid, "builds")
    if (root / "src" / "main.rs").exists():
        eid = p.add_node("entry:main", "entry-point", "src/main.rs", "src/main.rs")
        p.add_edge(rid, eid, "runs")
    for lib in (root / "src" / "lib.rs",):
        if lib.exists():
            lid = p.add_node("module:lib", "module", "src/lib.rs", "src/lib.rs")
            p.add_edge(rid, lid, "contains")


# --- CI -------------------------------------------------------------------

CI_PATTERNS = {
    ".github/workflows": "GitHub Actions",
    ".gitlab-ci.yml": "GitLab CI",
    "Jenkinsfile": "Jenkins",
    ".circleci/config.yml": "CircleCI",
    ".travis.yml": "Travis CI",
    "azure-pipelines.yml": "Azure Pipelines",
    "Makefile": "Make",
}


def detect_ci(p: Project) -> None:
    root = p.root
    rid = p.root_id()
    for pattern, label in CI_PATTERNS.items():
        candidate = root / pattern
        if candidate.exists():
            cid = p.add_node(f"ci:{label.lower().replace(' ', '-')}", "ci", label,
                              _rp(root, candidate))
            p.add_edge(rid, cid, "triggers")
            if candidate.is_dir():
                for wf in candidate.glob("*.yml"):
                    wid = p.add_node(f"ci:wf:{wf.stem}", "ci", wf.name,
                                      _rp(root, wf))
                    p.add_edge(cid, wid, "contains")


# --- Config files ---------------------------------------------------------

CONFIG_PATTERNS = {
    "*.env": "env", ".env": "env", "*.yaml": "config", "*.yml": "config",
    "*.toml": "config", "*.json": "config", "*.ini": "config",
    "*.properties": "config", "Dockerfile*": "docker", "docker-compose*": "docker",
    "*.conf": "config",
}

CONFIG_SKIP = {"package.json", "package-lock.json", "yarn.lock", "Cargo.lock",
               "pom.xml", "build.gradle", "pyproject.toml"}


def detect_configs(p: Project) -> None:
    root = p.root
    rid = p.root_id()
    seen: set[str] = set()
    for pattern in CONFIG_PATTERNS:
        for cf in root.glob(pattern):
            if cf.name in CONFIG_SKIP or cf.name in seen:
                continue
            seen.add(cf.name)
            cid = p.add_node(f"config:{cf.name}", "config", cf.name,
                              _rp(root, cf))
            p.add_edge(rid, cid, "configures")


# =========================================================================
# Main scanner
# =========================================================================

DETECTORS = [detect_java, detect_python, detect_cmake, detect_nodejs,
             detect_go, detect_rust, detect_ci, detect_configs]


def scan(root: Path) -> Project:
    p = Project(root)
    p.add_node(p.root_id(), "project", root.name, ".")
    for detector in DETECTORS:
        detector(p)
    return p


# =========================================================================
# Output generators
# =========================================================================

def to_dot(p: Project) -> str:
    lines = [
        f'digraph "project-{_esc(p.name)}" {{',
        "  rankdir=TB;",
        '  node [fontname="Helvetica",fontsize=10];',
        '  edge [fontname="Helvetica",fontsize=8];',
        "",
    ]
    for nid, n in sorted(p.nodes.items()):
        shape, color = NODE_TYPES.get(n["type"], ("box", "black"))
        label = _esc(n["label"][:40])
        lines.append(f'  "{_esc(nid)}" [label="{label}",shape={shape},color="{color}"];')
    lines.append("")
    seen_edges: set[tuple[str, str, str]] = set()
    for src, dst, etype in p.edges:
        key = (src, dst, etype)
        if key in seen_edges:
            continue
        seen_edges.add(key)
        style, color = EDGE_STYLE.get(etype, ("solid", "gray50"))
        lines.append(f'  "{_esc(src)}" -> "{_esc(dst)}" '
                     f'[label="{etype}",style={style},color="{color}"];')
    lines.append("}")
    return "\n".join(lines) + "\n"


def to_markdown(p: Project, dot_path: str | None = None) -> str:
    type_groups: dict[str, list[tuple[str, dict]]] = defaultdict(list)
    for nid, n in p.nodes.items():
        type_groups[n["type"]].append((nid, n))

    lines = [
        f"# Project Graph: {p.name}",
        "",
        f"**Type:** {', '.join(p.types) or 'unknown'}  ",
        f"**Nodes:** {len(p.nodes)}  **Edges:** {len(p.edges)}",
        "",
        "> This file is generated by `project_scan.py`. Re-run to refresh.",
        "",
    ]
    if dot_path:
        lines += [f"Diagram: [{Path(dot_path).name}]({Path(dot_path).name})", ""]

    TYPE_ORDER = ["project", "entry-point", "module", "build-target",
                  "ci", "config", "test-suite", "dependency", "script"]
    TYPE_LABEL = {
        "project": "## Project root",
        "entry-point": "## Entry points",
        "module": "## Modules / packages",
        "build-target": "## Build targets",
        "ci": "## CI / automation",
        "config": "## Config files",
        "test-suite": "## Test suites",
        "dependency": "## External dependencies",
        "script": "## Scripts",
    }
    for ntype in TYPE_ORDER:
        items = type_groups.get(ntype, [])
        if not items:
            continue
        lines.append(TYPE_LABEL.get(ntype, f"## {ntype}"))
        lines.append("")
        for nid, n in sorted(items):
            path_note = f" — `{n['path']}`" if n["path"] and n["path"] != "." else ""
            lines.append(f"- **{n['label']}** (`{nid}`){path_note}")
        lines.append("")

    # edges summary
    lines += ["## Relationships", ""]
    for src, dst, etype in sorted(set(p.edges)):
        sn = p.nodes.get(src, {}).get("label", src)
        dn = p.nodes.get(dst, {}).get("label", dst)
        lines.append(f"- `{sn}` --{etype}--> `{dn}`")
    lines.append("")
    return "\n".join(lines)


def _esc(value: str) -> str:
    return value.replace("\\", "\\\\").replace('"', '\\"')


# =========================================================================
# CLI
# =========================================================================

def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description="Scan a project and emit a navigation graph")
    ap.add_argument("target", nargs="?", default=".", help="project root (default: cwd)")
    ap.add_argument("--out-dir", default="", help="output dir (default: target)")
    ap.add_argument("--merge-kg", action="store_true",
                    help="add project nodes to the knowledge-graph cache")
    ap.add_argument("--dot-only", action="store_true",
                    help="only regenerate the .dot, skip PROJECT_GRAPH.md")
    ap.add_argument("--stats", action="store_true")
    args = ap.parse_args(argv)

    root = Path(args.target).resolve()
    if args.out_dir:
        out_dir = Path(args.out_dir).resolve()
    else:
        # avoid polluting the repo root with agent-workflow overhead;
        # write to agent-memory exports if scanning from within agents-workflow itself
        _aw_root = Path(__file__).resolve().parents[3]
        if root == _aw_root:
            out_dir = _aw_root / "agent-memory" / "exports" / "graph"
        else:
            out_dir = root
    out_dir.mkdir(parents=True, exist_ok=True)

    p = scan(root)

    if args.stats or True:
        from collections import Counter
        tc = Counter(n["type"] for n in p.nodes.values())
        print(f"Project: {p.name}  type={p.types}")
        print(f"Nodes: {len(p.nodes)}  Edges: {len(p.edges)}")
        print("  " + "  ".join(f"{k}={v}" for k, v in tc.most_common()))

    dot_path = out_dir / "project-graph.dot"
    dot_content = to_dot(p)
    dot_path.write_text(dot_content, encoding="utf-8")
    print(f"Wrote {dot_path}")

    if not args.dot_only:
        md_path = out_dir / "PROJECT_GRAPH.md"
        md_content = to_markdown(p, str(dot_path))
        md_path.write_text(md_content, encoding="utf-8")
        print(f"Wrote {md_path}")

    if args.merge_kg:
        _merge_into_kg(p, root)

    return 0


def _merge_into_kg(p: Project, root: Path) -> None:
    try:
        sys.path.insert(0, str(REPO_ROOT / "skills" / "knowledge-graph" / "scripts"))
        from graph_core import GRAPH_CACHE, Graph, Node, Edge, edge_weight  # type: ignore
        g = Graph.load(GRAPH_CACHE)
        for nid, n in p.nodes.items():
            g.add_node(Node(id=nid, type=n["type"], label=n["label"],
                            path=n["path"], text=n["label"]))
        for src, dst, etype in p.edges:
            g.add_edge(src, dst, etype)
        g.save(GRAPH_CACHE)
        print(f"Merged {len(p.nodes)} nodes into {GRAPH_CACHE}")
    except Exception as exc:
        print(f"Warning: could not merge into knowledge-graph: {exc}", file=sys.stderr)


if __name__ == "__main__":
    raise SystemExit(main())
