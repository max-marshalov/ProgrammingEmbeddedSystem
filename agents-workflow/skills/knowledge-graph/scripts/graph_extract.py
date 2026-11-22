#!/usr/bin/env python3
"""Build the knowledge graph from repo corpora: memory, context, specs, adr, docs,
skills, and code (Java / C / C++ / Python).

The repo already encodes relationships implicitly (PR footers, spec IDs, tags, ROUTER
combinations, FSM order, code imports); this module materializes them as typed edges.
"""

from __future__ import annotations

import re
from pathlib import Path

from graph_core import (
    BUNDLE_ROOT, REPO_ROOT, Graph, Node, content_terms, normalize_ws, rel_path, shorten,
)

MEMORY_ROOT = REPO_ROOT / "agent-memory"
SESSIONS_ROOT = MEMORY_ROOT / "sessions"
CONTEXT_ROOT = REPO_ROOT / ".agents" / "context"
SPECS_ROOT = REPO_ROOT / "specs"
ADRS_ROOT = REPO_ROOT / "adrs"
DOCS_ROOT = REPO_ROOT / "docs"
SKILLS_ROOT = BUNDLE_ROOT / "skills"
TASKS_ROOT = REPO_ROOT / "tasks"
KB_ROOT = REPO_ROOT / "knowledge-base"
ROUTER_PATH = SKILLS_ROOT / "ROUTER.md"
AGENTS_PATH = BUNDLE_ROOT / "AGENTS.md"

SESSION_FILES = ("context.md", "summary.md", "spec-analysis.md", "reasoning.md", "notes.md")
CORPORA = ("memory", "context", "specs", "adr", "docs", "skills", "code", "knowledge")

CODE_EXT = {".py", ".java", ".c", ".h", ".cpp", ".hpp", ".cc", ".cxx", ".hh"}
KB_EXCLUDE = {"INDEX.md"}
CODE_EXCLUDE_DIRS = {".git", ".cache", "node_modules", ".claude", ".vscode",
                     "exports", "__pycache__", ".idea", "vendor"}
MAX_CODE_BYTES = 400_000
TEXT_CAP = 2000  # searchable blob cap per node

# --- regex conventions ----------------------------------------------------
RE_WIKILINK = re.compile(r"\[\[([^\]]+)\]\]")
RE_SPEC = re.compile(r"\bR-[A-Z0-9]+\b")
RE_ISSUE = re.compile(r"(?:Fixes\s+)?#(\d+)\b")
RE_TASK = re.compile(
    r"\btasks/(T-(?:\d{8}-[a-z0-9]+(?:-[a-z0-9]+)*|\d+))\.md\b"
    r"|\b(T-(?:\d{8}-[a-z0-9]+(?:-[a-z0-9]+)*|\d+))\b"
)
RE_BACKTICK = re.compile(r"`([a-z0-9][a-z0-9-]+)`")
RE_MD_LINK = re.compile(r"\[[^\]]+\]\(([^)]+)\)")
RE_H1 = re.compile(r"^#\s+(.+)$", re.MULTILINE)
RE_FRONT_NAME = re.compile(r"^name:\s*(.+?)\s*$", re.MULTILINE)
RE_FRONT_DESC = re.compile(r"^description:\s*(.+?)\s*$", re.MULTILINE)
RE_SPEC_ID = re.compile(r"^Spec ID:\s*(R-[A-Z0-9]+)", re.MULTILINE)

# code
RE_PY_IMPORT = re.compile(r"^\s*(?:from\s+([\w.]+)\s+import|import\s+([\w.]+))", re.MULTILINE)
RE_PY_DEF = re.compile(r"^(?:class|def)\s+(\w+)", re.MULTILINE)
RE_JAVA_IMPORT = re.compile(r"^\s*import\s+(?:static\s+)?([\w.]+)\s*;", re.MULTILINE)
RE_JAVA_TYPE = re.compile(r"^\s*(?:public\s+|final\s+|abstract\s+)*"
                          r"(?:class|interface|enum|record)\s+(\w+)", re.MULTILINE)
RE_C_INCLUDE = re.compile(r'^\s*#\s*include\s+"([^"]+)"', re.MULTILINE)


def _is_placeholder_spec(spec_id: str) -> bool:
    """Skip template placeholders like R-XXX / R-NNN that appear in docs."""
    suffix = spec_id.split("-", 1)[-1]
    return not any(ch.isdigit() for ch in suffix) and len(set(suffix)) <= 1


def read(path: Path) -> str:
    try:
        return path.read_text(encoding="utf-8")
    except (OSError, UnicodeDecodeError):
        return ""


def first_heading(text: str, fallback: str) -> str:
    m = RE_H1.search(text)
    return normalize_ws(m.group(1)) if m else fallback


def cap(text: str) -> str:
    text = normalize_ws(text)
    return text[:TEXT_CAP]


# ==========================================================================
# Builder
# ==========================================================================
class Builder:
    def __init__(self, corpora: set[str]) -> None:
        self.g = Graph()
        self.corpora = corpora
        self.fulltext: dict[str, str] = {}          # node id -> full text for edge scan
        self.slug_index: dict[str, str] = {}        # slug/label -> node id
        self.py_files: dict[str, str] = {}          # module-ish key -> node id
        self.java_types: dict[str, str] = {}        # simple class name -> node id
        self.spec_by_file: dict[str, str] = {}      # spec filename stem -> spec node id

    # ---- node passes ----
    def add(self, node_id: str, ntype: str, label: str, path: str | None,
            text: str) -> Node:
        node = self.g.add_node(Node(id=node_id, type=ntype, label=label,
                                    path=path, text=cap(text)))
        self.fulltext[node_id] = text
        for key in {node_id, node_id.split(":", 1)[-1], label.lower()}:
            self.slug_index.setdefault(_slug(key), node_id)
        return node

    def build(self) -> Graph:
        if "memory" in self.corpora:
            self._memory_nodes()
        if "context" in self.corpora:
            self._context_nodes()
        if "specs" in self.corpora:
            self._spec_nodes()
        if "adr" in self.corpora:
            self._adr_nodes()
        if "docs" in self.corpora:
            self._doc_nodes()
        if "skills" in self.corpora:
            self._skill_nodes()
        if "knowledge" in self.corpora:
            self._knowledge_nodes()
        if "code" in self.corpora:
            self._code_nodes()
        # edge passes (after all nodes exist)
        self._reference_edges()
        if "code" in self.corpora:
            self._code_edges()
        if "skills" in self.corpora:
            self._skill_edges()
        if "memory" in self.corpora:
            self._cooccurrence_edges()
        self.g.meta = {"corpora": sorted(self.corpora), "repo": rel_path(REPO_ROOT)}
        return self.g

    # ---- memory ----
    def _memory_nodes(self) -> None:
        if not SESSIONS_ROOT.exists():
            return
        for d in sorted(p for p in SESSIONS_ROOT.iterdir() if p.is_dir()):
            text = "\n".join(read(d / f) for f in SESSION_FILES)
            self.add(f"session:{d.name}", "session", d.name, rel_path(d), text)

    # ---- context ----
    def _context_nodes(self) -> None:
        if not CONTEXT_ROOT.exists():
            return
        for d in sorted(p for p in CONTEXT_ROOT.iterdir() if p.is_dir()):
            files = {f.name: read(f) for f in d.glob("*.md")}
            text = "\n".join(files.values())
            topic_id = f"context-topic:{d.name}"
            self.add(topic_id, "context-topic", d.name, rel_path(d), text)
            for fname, ntype in (("decisions.md", "decision"), ("findings.md", "finding")):
                for title in _md_sections(files.get(fname, "")):
                    nid = f"{ntype}:{d.name}/{_slug(title)}"
                    self.add(nid, ntype, title, rel_path(d / fname), title)
                    self.g.add_edge(nid, topic_id, "derived-from")

    # ---- specs ----
    def _spec_nodes(self) -> None:
        if not SPECS_ROOT.exists():
            return
        for p in sorted(SPECS_ROOT.glob("*.md")):
            if p.name in ("spec.md", "INDEX.md", "CHANGELOG.md") or "templates" in p.parts:
                continue
            text = read(p)
            m = RE_SPEC_ID.search(text)
            spec_id = m.group(1) if m else f"R-{_slug(p.stem).upper()}"
            nid = f"spec:{spec_id}"
            self.add(nid, "spec", first_heading(text, p.stem), rel_path(p), text)
            self.spec_by_file[p.stem] = nid

    # ---- adr ----
    def _adr_nodes(self) -> None:
        if not ADRS_ROOT.exists():
            return
        for p in sorted(ADRS_ROOT.glob("*.md")):
            if p.name.lower() in ("readme.md", "index.md"):
                continue
            if p.stem.startswith("ADR-"):
                key = p.stem
            else:
                m = re.match(r"(\d{3,4})", p.stem)
                key = m.group(1) if m else _slug(p.stem)
            text = read(p)
            self.add(f"adr:{key}", "adr", first_heading(text, p.stem), rel_path(p), text)

    # ---- docs ----
    def _doc_nodes(self) -> None:
        if not DOCS_ROOT.exists():
            return
        for p in sorted(DOCS_ROOT.glob("**/*.md")):
            rp = rel_path(p)
            text = read(p)
            self.add(f"doc:{rp}", "doc", first_heading(text, p.stem), rp, text)

    # ---- knowledge library ----
    def _knowledge_nodes(self) -> None:
        """Each knowledge-base topic becomes a `knowledge` node.

        Findings and sources are inlined into the node's searchable text.
        Referenced URLs and spec IDs become edges in the reference pass.
        """
        if not KB_ROOT.exists():
            return
        for p in sorted(KB_ROOT.glob("*.md")):
            if p.name in {"README.md", "INDEX.md"}:
                continue
            text = read(p)
            self.add(f"knowledge:{p.stem}", "knowledge", first_heading(text, p.stem), rel_path(p), text)
        for d in sorted(KB_ROOT.iterdir()):
            if not d.is_dir() or d.name.startswith("."):
                continue
            if d.name == "INDEX.md":
                continue
            findings = read(d / "findings.md")
            sources = read(d / "sources.md")
            meta_path = d / "meta.json"
            title = d.name
            tags: list[str] = []
            if meta_path.exists():
                try:
                    import json as _json
                    meta = _json.loads(meta_path.read_text(encoding="utf-8"))
                    title = meta.get("title", title)
                    tags = meta.get("tags", [])
                except Exception:
                    pass
            text = findings + "\n" + sources
            nid = f"knowledge:{d.name}"
            node = self.add(nid, "knowledge", title, rel_path(d), text)
            if tags:
                node.attrs["tags"] = tags

    # ---- skills ----
    def _skill_nodes(self) -> None:
        if not SKILLS_ROOT.exists():
            return
        for p in sorted(SKILLS_ROOT.glob("*/SKILL.md")):
            text = read(p)
            nm = RE_FRONT_NAME.search(text)
            name = nm.group(1).strip().strip('"') if nm else p.parent.name
            desc = RE_FRONT_DESC.search(text)
            label = name
            blob = (desc.group(1) if desc else "") + "\n" + text
            self.add(f"skill:{name}", "skill", label, rel_path(p), blob)
            # also index by directory name so cross-links resolve
            self.slug_index.setdefault(_slug(p.parent.name), f"skill:{name}")

    # ---- code ----
    def _code_nodes(self) -> None:
        for p in _walk_code():
            rp = rel_path(p)
            try:
                if p.stat().st_size > MAX_CODE_BYTES:
                    continue
            except OSError:
                continue
            text = read(p)
            if not text:
                continue
            fid = f"file:{rp}"
            self.add(fid, "file", rp, rp, text)
            ext = p.suffix.lower()
            if ext == ".py":
                self.py_files[_py_module_key(rp)] = fid
                self.py_files.setdefault(p.stem, fid)
                for sym in dict.fromkeys(RE_PY_DEF.findall(text)):
                    sid = f"symbol:{rp}::{sym}"
                    self.add(sid, "symbol", sym, rp, sym)
                    self.g.add_edge(fid, sid, "references", weight=1.0, kind="defines")
            elif ext == ".java":
                for sym in dict.fromkeys(RE_JAVA_TYPE.findall(text)):
                    self.java_types.setdefault(sym, fid)
                    sid = f"symbol:{rp}::{sym}"
                    self.add(sid, "symbol", sym, rp, sym)
                    self.g.add_edge(fid, sid, "references", weight=1.0, kind="defines")

    # ---- edges: references / specs / issues / tasks / wikilinks ----
    def _reference_edges(self) -> None:
        for nid, text in list(self.fulltext.items()):
            ntype = self.g.nodes[nid].type
            if ntype in ("file", "symbol"):
                continue  # code refs handled separately (avoid noise)
            for spec_id in set(RE_SPEC.findall(text)):
                target = f"spec:{spec_id}"
                if target == nid or _is_placeholder_spec(spec_id):
                    continue
                self.g.ensure_node(target, "spec", spec_id)
                etype = "implements" if ntype in ("session", "task") else "references"
                self.g.add_edge(nid, target, etype)
            for n in set(m.group(1) for m in RE_ISSUE.finditer(text)):
                target = f"issue:{n}"
                self.g.ensure_node(target, "issue", f"#{n}")
                self.g.add_edge(nid, target, "fixes")
            for a, b in RE_TASK.findall(text):
                tkey = a or b
                target = f"task:{tkey}"
                self.g.ensure_node(target, "task", tkey)
                self.g.add_edge(nid, target, "logs")
            for raw in set(RE_WIKILINK.findall(text)):
                tgt = self._resolve_wikilink(raw)
                if tgt and tgt != nid:
                    self.g.add_edge(nid, tgt, "references")
            if ntype in ("doc", "spec", "adr"):
                for link in set(RE_MD_LINK.findall(text)):
                    tgt = self._resolve_md_link(nid, link)
                    if tgt and tgt != nid:
                        self.g.add_edge(nid, tgt, "references")

    def _resolve_wikilink(self, raw: str) -> str | None:
        raw = raw.split("|")[0].strip()
        if ":" in raw and raw.split(":", 1)[0] in {n.split(":")[0] for n in self.g.nodes}:
            return raw if raw in self.g.nodes else None
        if RE_SPEC.fullmatch(raw):
            return self.g.ensure_node(f"spec:{raw}", "spec", raw).id
        return self.slug_index.get(_slug(raw))

    def _resolve_md_link(self, src_id: str, link: str) -> str | None:
        link = link.split("#")[0].strip()
        if not link or link.startswith(("http://", "https://", "mailto:")):
            return None
        src = self.g.nodes[src_id].path
        base = (REPO_ROOT / src).parent if src else REPO_ROOT
        target = (base / link).resolve()
        rp = rel_path(target)
        for cand in (f"doc:{rp}", f"spec:{rp}"):
            if cand in self.g.nodes:
                return cand
        return self.slug_index.get(_slug(Path(link).stem))

    # ---- edges: code imports/includes + spec annotations ----
    def _code_edges(self) -> None:
        for nid, text in list(self.fulltext.items()):
            if self.g.nodes[nid].type != "file":
                continue
            path = self.g.nodes[nid].path or ""
            ext = Path(path).suffix.lower()
            if ext == ".py":
                for a, b in RE_PY_IMPORT.findall(text):
                    mod = (a or b).strip()
                    tgt = self.py_files.get(_py_module_key(mod)) or \
                        self.py_files.get(mod.split(".")[-1])
                    if tgt and tgt != nid:
                        self.g.add_edge(nid, tgt, "imports")
            elif ext == ".java":
                for fqn in RE_JAVA_IMPORT.findall(text):
                    tgt = self.java_types.get(fqn.split(".")[-1])
                    if tgt and tgt != nid:
                        self.g.add_edge(nid, tgt, "imports")
            elif ext in (".c", ".h", ".cpp", ".hpp", ".cc", ".cxx", ".hh"):
                base = (REPO_ROOT / path).parent
                for inc in RE_C_INCLUDE.findall(text):
                    tgt = f"file:{rel_path((base / inc).resolve())}"
                    if tgt in self.g.nodes and tgt != nid:
                        self.g.add_edge(nid, tgt, "imports")
            # spec annotations in code comments
            for spec_id in set(RE_SPEC.findall(text)):
                if _is_placeholder_spec(spec_id):
                    continue
                tgt = f"spec:{spec_id}"
                if tgt in self.g.nodes:
                    self.g.add_edge(nid, tgt, "implements")

    # ---- edges: skill graph (combinations / fsm / cross-links / intents) ----
    def _skill_edges(self) -> None:
        def sid(name: str) -> str | None:
            cand = f"skill:{name}"
            return cand if cand in self.g.nodes else self.slug_index.get(_slug(name))

        # cross-links: backticked skill names inside each SKILL body
        skill_names = {n.split(":", 1)[1] for n in self.g.nodes if n.startswith("skill:")}
        for nid, text in list(self.fulltext.items()):
            if not nid.startswith("skill:"):
                continue
            self_name = nid.split(":", 1)[1]
            for ref in set(RE_BACKTICK.findall(text)):
                if ref in skill_names and ref != self_name:
                    self.g.add_edge(nid, f"skill:{ref}", "references")

        # combinations + intents parsed from AGENTS.md / ROUTER.md (source of truth)
        for combo in _parse_combinations():
            ids = [s for s in (sid(name) for name in combo) if s]
            for i in range(len(ids)):
                for j in range(i + 1, len(ids)):
                    self.g.add_edge(ids[i], ids[j], "combines-with")
                    self.g.add_edge(ids[j], ids[i], "combines-with")
        for skill_name, intents in _parse_intents().items():
            s = sid(skill_name)
            if s:
                merged = sorted(set(self.g.nodes[s].attrs.get("intents", []) + intents))
                self.g.nodes[s].attrs["intents"] = merged

        # FSM order (documented in AGENTS.md §5)
        for a, b, etype in (
            ("issue-workflow", "git-workflow", "precedes"),
            ("spec-workflow", "code-review", "precedes"),
        ):
            sa, sb = sid(a), sid(b)
            if sa and sb:
                self.g.add_edge(sa, sb, etype)

        # skill tree: child part-of parent. The edge is declared by each skill in
        # its own frontmatter (`metadata.hub`), so the graph and skills/TREE.md
        # cannot drift apart; the list below is the fallback for skills that
        # predate the field.
        declared = _declared_hub_edges()
        for child, parent in declared or (
            ("software-craft", "project-workflow"),
            ("kotlin-best-practices", "software-craft"),
            ("compiler-engineering", "software-craft"),
            ("code-review", "software-craft"),
            ("refactoring", "software-craft"),
        ):
            sc, sp = sid(child), sid(parent)
            if sc and sp:
                self.g.add_edge(sc, sp, "part-of")

        # vendor (external submodule) skills part-of their declared tree parent
        # (documented in skills/VENDOR.md; surfaced into skills/ by skill_forge.py)
        for vchild, vparent in _vendor_partof_edges():
            sc, sp = sid(vchild), sid(vparent)
            if sc and sp:
                self.g.add_edge(sc, sp, "part-of")

    # ---- edges: memory tag co-occurrence ----
    def _cooccurrence_edges(self) -> None:
        tags_path = SESSIONS_ROOT / "TAGS.md"
        text = read(tags_path)
        by_session: dict[str, set[str]] = {}
        for line in text.splitlines():
            cells = [c.strip() for c in line.split("|")]
            if len(cells) < 4:
                continue
            m = re.search(r"`([^`]+)`", cells[1])
            if not m:
                continue
            tags = set(re.findall(r"`([^`]+)`", cells[3]))
            if tags:
                by_session[f"session:{m.group(1)}"] = tags
        sessions = [s for s in by_session if s in self.g.nodes]
        for i in range(len(sessions)):
            for j in range(i + 1, len(sessions)):
                shared = by_session[sessions[i]] & by_session[sessions[j]]
                if shared:
                    w = min(0.4 + 0.2 * len(shared), 1.5)
                    self.g.add_edge(sessions[i], sessions[j], "co-occurs", weight=w)
                    self.g.add_edge(sessions[j], sessions[i], "co-occurs", weight=w)


# --- module-level helpers --------------------------------------------------
def _slug(value: str) -> str:
    s = re.sub(r"[^a-z0-9]+", "-", value.lower()).strip("-")
    return s or "x"


def _md_sections(text: str) -> list[str]:
    return [normalize_ws(m) for m in re.findall(r"^#{2,3}\s+(.+)$", text, re.MULTILINE)]


def _py_module_key(value: str) -> str:
    return value.replace("\\", "/").removesuffix(".py").replace("/", ".").strip(".")


def _walk_code():
    for p in REPO_ROOT.rglob("*"):
        if not p.is_file() or p.suffix.lower() not in CODE_EXT:
            continue
        if any(part in CODE_EXCLUDE_DIRS for part in p.parts):
            continue
        yield p


def _parse_combinations() -> list[list[str]]:
    """Skill combinations from AGENTS.md '## 3. Required Skill Combinations' table."""
    text = read(AGENTS_PATH)
    combos: list[list[str]] = []
    block = re.search(r"##\s*3\..*?Required Skill Combinations(.*?)(?=\n##\s|\Z)",
                      text, re.DOTALL)
    region = block.group(1) if block else text
    for line in region.splitlines():
        if "`" not in line or not line.strip().startswith("|"):
            continue
        names = re.findall(r"`([a-z0-9][a-z0-9-]+)`", line)
        if len(names) >= 2:
            combos.append(names)
    return combos


def _parse_intents() -> dict[str, list[str]]:
    """Collect intent -> skill rows from every two-column table in ROUTER.md."""
    text = read(ROUTER_PATH)
    out: dict[str, list[str]] = {}
    for line in text.splitlines():
        if not line.strip().startswith("|"):
            continue
        cells = [c.strip() for c in line.strip().strip("|").split("|")]
        if len(cells) != 2 or cells[0].lower() == "intent":
            continue
        if set(cells[0]) <= {"-", " ", ":"}:
            continue
        for skill in re.findall(r"`([a-z0-9][a-z0-9-]+)`", cells[1]):
            out.setdefault(skill, []).append(cells[0])
    return out


def _declared_hub_edges() -> list[tuple[str, str]]:
    """(skill, hub) pairs declared in each SKILL.md frontmatter `metadata.hub`.

    Read with a line scan rather than a YAML parser: skill frontmatter is flat by
    contract (skills/AUTHORING.md), and this module is stdlib-only.
    """
    edges: list[tuple[str, str]] = []
    for skill_md in sorted(SKILLS_ROOT.glob("*/SKILL.md")):
        try:
            text = skill_md.read_text(encoding="utf-8", errors="replace")
        except OSError:
            continue
        lines = text.splitlines()
        if not lines or lines[0].strip() != "---":
            continue
        in_metadata = False
        for line in lines[1:]:
            if line.strip() == "---":
                break
            if re.match(r"^metadata:\s*$", line):
                in_metadata = True
                continue
            if in_metadata and not line[:1].isspace():
                in_metadata = False
            if in_metadata:
                m = re.match(r"^\s+hub:\s*(\S+)\s*$", line)
                if m:
                    edges.append((skill_md.parent.name, m.group(1).strip('"\'')))
    return edges


def _vendor_partof_edges() -> list[tuple[str, str]]:
    """Vendor skills -> their declared tree parent, parsed from skills/VENDOR.md.

    Manifest columns: path | upstream | commit | tree-parent | skills_root | layout.
    Supports two upstream layouts: 'dir' (<root>/<name>/SKILL.md) and
    'flat' (<root>/<name>.md, Claude Code skill files).
    """
    vendor_md = SKILLS_ROOT / "VENDOR.md"
    text = read(vendor_md)
    edges: list[tuple[str, str]] = []
    for line in text.splitlines():
        s = line.strip()
        if not s.startswith("|") or "---" in s or "Submodule path" in s:
            continue
        cells = [c.strip().strip("`").strip() for c in s.strip("|").split("|")]
        if len(cells) < 4 or not cells[0].startswith("vendor/"):
            continue
        parent = cells[3]
        skills_root = cells[4] if len(cells) > 4 and cells[4] else "skills"
        layout = cells[5] if len(cells) > 5 and cells[5] in ("dir", "flat") else "dir"
        sdir = BUNDLE_ROOT / cells[0] / skills_root
        if not sdir.is_dir():
            continue
        if layout == "flat":
            for p in sorted(sdir.glob("*.md")):
                if re.search(r"^name:\s*\S", read(p), re.MULTILINE):
                    edges.append((p.stem, parent))
        else:
            for p in sorted(sdir.glob("*/SKILL.md")):
                edges.append((p.parent.name, parent))
    return edges


def build_graph(corpora: set[str] | None = None) -> Graph:
    corpora = set(CORPORA) if corpora is None else corpora
    return Builder(corpora).build()


def lexical_score(node: Node, terms: list[str], query: str) -> float:
    """Seed scoring: weight matches in label/path/text; phrase bonus."""
    if not terms:
        return 0.0
    label = node.label.lower()
    path = (node.path or "").lower()
    body = node.text.lower()
    score = 0.0
    for t in terms:
        # whole-word matching: substring matching made "me" hit "memory" and
        # "java" hit "javascript", which shadowed the correct skill
        pat = re.compile(rf"(?<![a-z0-9_]){re.escape(t)}(?![a-z0-9_])")
        if pat.search(label):
            score += 8.0
        if pat.search(path):
            score += 4.0
        if pat.search(body):
            score += 1.5
    if query and query.lower() in label:
        score += 20.0
    elif query and query.lower() in body:
        score += 6.0
    # node-type prior: prefer durable knowledge over raw code symbols as seeds
    score *= {"symbol": 0.5, "file": 0.8}.get(node.type, 1.0)
    return score


__all__ = ["build_graph", "lexical_score", "content_terms", "shorten", "CORPORA"]
