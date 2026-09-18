#!/usr/bin/env python3
"""skill-forge: create, register, and check domain best-practices skills.

Workflow when a technology skill is missing:

  1. skill_forge.py check "Go"               → reports "not found", suggests name
  2. deep_research.py plan "Go best practices"  → research plan
  3. deep_research.py search "..."            → gather evidence, store-findings to KB
  4. skill_forge.py scaffold go-best-practices → writes SKILL.md template + dirs
     (agent edits the template: fills placeholders from research)
  5. skill_forge.py register go-best-practices → wires ROUTER.md, rebuilds graph
  6. Use the new skill immediately

Subcommands:
  check  <tech>       search existing skills for a technology name
  list                list all skills with their descriptions
  scaffold <name>     create the skill directory + SKILL.md template
  register <name>     wire a completed skill into ROUTER.md and rebuild the
                      knowledge-graph cache (frontmatter descriptions are the
                      primary routing mechanism; ROUTER.md is the intent index)
  validate <name>     check the skill passes the quality gate (no unfilled placeholders,
                      required sections present)
  vendor <action>     manage external skills vendored as git submodules:
                      link | unlink | status | list (see skills/VENDOR.md)
"""

from __future__ import annotations

import argparse
import os
import re
import shutil
import subprocess
import sys
from datetime import UTC, datetime
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[3]
SKILLS_ROOT = REPO_ROOT / "skills"
ROUTER_MD = SKILLS_ROOT / "ROUTER.md"
VENDOR_MD = SKILLS_ROOT / "VENDOR.md"
GITIGNORE = REPO_ROOT / ".gitignore"
TEMPLATE_PATH = SKILLS_ROOT / "skill-forge" / "references" / "skill-template.md"

VENDOR_GI_BEGIN = "# >>> managed by skill_forge.py vendor >>> (do not edit)"
VENDOR_GI_END = "# <<< managed by skill_forge.py vendor <<<"

MIN_H2_COUNT = 5
PLACEHOLDER_RE = re.compile(r"<!--[^>]+-->")

# --- Agent Skills specification limits (agentskills.io/specification) --------
NAME_RE = re.compile(r"^(?!-)(?!.*--)[a-z0-9-]{1,64}(?<!-)$")
MAX_DESCRIPTION_CHARS = 1024
MAX_COMPATIBILITY_CHARS = 500
MAX_BODY_LINES = 500          # spec: keep SKILL.md under 500 lines
SOFT_BODY_LINES = 150         # this repo's own target (skills/AUTHORING.md)

# Frontmatter keys: the six spec keys, plus host extensions that other agents
# ignore harmlessly. Anything outside this set is a typo or a portability trap.
SPEC_KEYS = {"name", "description", "license", "compatibility", "metadata", "allowed-tools"}
HOST_KEYS = {"disable-model-invocation", "user-invocable", "when_to_use",
             "argument-hint", "arguments", "model", "effort", "context", "agent",
             "background", "paths", "shell", "hooks", "disallowed-tools"}

# Section gate per `metadata.kind`. Every skill owes two things: a section that
# says what to do by default, and a section that says where the hard boundaries
# are. Each kind then adds the bar it specifically owes. Entries are
# (human label, case-insensitive regex matched against the H2 headings).
_ACTIONABLE = ("an actionable section (default approach / workflow / process / modes)",
               r"default approach|workflow|process|core flow|mode \d|procedure"
               r"|steps|review order|build|quer(y|ies)|required")
_BOUNDARY = ("a boundary section (guardrails / stop rules / checklist / failure handling)",
             r"guardrail|stop rule|checklist|failure handling|permission|boundar"
             r"|entry criteria|core rules")

SECTION_RULES: dict[str, list[tuple[str, str]]] = {
    # Language/framework skills scaffolded from the canonical template.
    "technology": [
        _ACTIONABLE, _BOUNDARY,
        ("## Default Approach", r"default approach"),
        ("## Testing", r"testing"),
        ("## Review Checklist", r"review checklist"),
    ],
    # Discipline hubs: must route to their branches (skills/TREE.md).
    "discipline": [
        _ACTIONABLE, _BOUNDARY,
        ("a branches section routing to the hub's branch skills", r"branch"),
    ],
    # Process/workflow skills.
    "process": [_ACTIONABLE, _BOUNDARY],
    # Toolkit skills wrapping an external tool or format.
    "toolkit": [_ACTIONABLE, _BOUNDARY],
}
DEFAULT_KIND = "technology"


# ---------------------------------------------------------------------------
# Helpers
# ---------------------------------------------------------------------------

def _read(path: Path) -> str:
    return path.read_text(encoding="utf-8") if path.exists() else ""


def _write(path: Path, content: str) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(content, encoding="utf-8")


def _slugify(value: str) -> str:
    s = re.sub(r"[^a-z0-9]+", "-", value.lower()).strip("-")
    return s or "skill"


def _split_frontmatter(text: str) -> tuple[str, str]:
    """Return (frontmatter_block, body). Empty frontmatter if the file has none."""
    lines = text.splitlines(keepends=True)
    if not lines or lines[0].strip() != "---":
        return "", text
    for i in range(1, len(lines)):
        if lines[i].strip() == "---":
            return "".join(lines[1:i]), "".join(lines[i + 1:]).lstrip("\n")
    return "", text          # unterminated frontmatter: treat the file as body


def _fenced_ranges(text: str) -> list[tuple[int, int]]:
    """Character ranges covered by ``` fenced code blocks."""
    ranges: list[tuple[int, int]] = []
    open_at: int | None = None
    pos = 0
    for line in text.splitlines(keepends=True):
        if line.lstrip().startswith("```"):
            if open_at is None:
                open_at = pos
            else:
                ranges.append((open_at, pos + len(line)))
                open_at = None
        pos += len(line)
    if open_at is not None:
        ranges.append((open_at, len(text)))
    return ranges


def _in_code_span(text: str, start: int, end: int,
                  fences: list[tuple[int, int]] | None = None) -> bool:
    """True if text[start:end] sits inside a fenced block or a backtick span."""
    for lo, hi in (fences if fences is not None else _fenced_ranges(text)):
        if lo <= start < hi:
            return True
    line_start = text.rfind("\n", 0, start) + 1
    if text[line_start:line_start + 4] == "    ":
        return True
    return text[line_start:start].count("`") % 2 == 1


def _body(text: str) -> str:
    return _split_frontmatter(text)[1]


def _frontmatter(text: str) -> dict[str, str]:
    """Flat frontmatter map. Nested maps are flattened as 'metadata.kind'.

    Deliberately not a YAML parser: skills must keep frontmatter flat and simple,
    and adding a PyYAML dependency to a stdlib-only helper is not worth it. Block
    scalars ('>' / '|') are joined into a single line.
    """
    fm_text, _ = _split_frontmatter(text)
    out: dict[str, str] = {}
    parent: str | None = None
    pending_key: str | None = None
    pending: list[str] = []

    def flush() -> None:
        nonlocal pending_key, pending
        if pending_key is not None:
            out[pending_key] = " ".join(x.strip() for x in pending).strip()
        pending_key, pending = None, []

    for raw in fm_text.splitlines():
        if not raw.strip() or raw.lstrip().startswith("#"):
            continue
        indented = raw[:1].isspace()
        m = re.match(r"^(\s*)([A-Za-z0-9_.-]+):\s*(.*)$", raw)
        if not m:
            if pending_key is not None:
                pending.append(raw)
            continue
        indent, key, value = m.group(1), m.group(2), m.group(3).strip()
        if indented and parent:
            flush()
            out[f"{parent}.{key}"] = value.strip().strip('"').strip("'")
            continue
        flush()
        parent = None
        if value in ("", ">", "|", ">-", "|-"):
            if value == "":
                parent = key           # a nested map follows
                out.setdefault(key, "")
            else:
                pending_key = key      # a block scalar follows
            continue
        out[key] = value.strip().strip('"').strip("'")
    flush()
    return out


def _skill_dir(name: str) -> Path:
    return SKILLS_ROOT / name


def _skill_md(name: str) -> Path:
    return _skill_dir(name) / "SKILL.md"


def _all_skills() -> dict[str, dict]:
    """Return {name: {description, path}} for every skill with a SKILL.md."""
    skills = {}
    for p in sorted(SKILLS_ROOT.glob("*/SKILL.md")):
        text = _read(p)
        nm = re.search(r"^name:\s*(.+?)\s*$", text, re.MULTILINE)
        desc = re.search(r"^description:\s*(.+?)\s*$", text, re.MULTILINE)
        name = nm.group(1).strip().strip('"') if nm else p.parent.name
        description = desc.group(1).strip().strip('"') if desc else ""
        skills[name] = {"description": description, "path": str(p), "dir": p.parent.name}
    return skills


def _now_date() -> str:
    return datetime.now(UTC).date().isoformat()


# ---------------------------------------------------------------------------
# Commands
# ---------------------------------------------------------------------------

def cmd_check(a: argparse.Namespace) -> int:
    query = a.tech.lower()
    skills = _all_skills()
    # exact match
    if query in skills or f"{query}-best-practices" in skills:
        found = query if query in skills else f"{query}-best-practices"
        print(f"Found: skill '{found}'")
        print(f"  {skills[found]['description'][:120]}")
        print(f"  Path: {skills[found]['path']}")
        return 0
    # fuzzy: skill NAME or dir contains the query (avoid spurious body matches)
    matches = [(n, s) for n, s in skills.items()
               if query in n or query in Path(s["path"]).parent.name.lower()]
    if matches:
        print(f"No exact skill for '{a.tech}', but related skills found:")
        for n, s in matches:
            print(f"  - {n}: {s['description'][:100]}")
        return 1
    # nothing
    print(f"No skill found for '{a.tech}'.")
    suggested = _slugify(a.tech) + "-best-practices"
    print(f"Suggested name: '{suggested}'")
    print()
    print("Next steps:")
    print(f"  1. python skills/deep-research/scripts/deep_research.py local-first \"{a.tech} best practices\"")
    print(f"  2. python skills/deep-research/scripts/deep_research.py plan \"{a.tech} best practices\"")
    print(f"  3. python skills/deep-research/scripts/deep_research.py search \"{a.tech} idioms patterns\"")
    print(f"  4. python skills/skill-forge/scripts/skill_forge.py scaffold {suggested}")
    print(f"     (fill in the SKILL.md template with research findings)")
    print(f"  5. python skills/skill-forge/scripts/skill_forge.py register {suggested}")
    return 1


def cmd_list(_a: argparse.Namespace) -> int:
    for name, s in _all_skills().items():
        print(f"  {name:<35} {s['description'][:80]}")
    return 0


def cmd_scaffold(a: argparse.Namespace) -> int:
    name = a.name.strip()
    skill_dir = _skill_dir(name)
    skill_file = _skill_md(name)

    if skill_file.exists():
        print(f"Skill '{name}' already exists at {skill_file}")
        print("Edit it directly and run `register` when done.")
        return 0

    # derive human-readable title from name
    title_raw = re.sub(r"-best-practices$", "", name)
    title = title_raw.replace("-", " ").title() + " Best Practices"
    tech = title_raw.replace("-", " ").title()

    content = _build_scaffold(name, title, tech)
    _write(skill_file, content)

    # create stub references file
    refs_path = skill_dir / "references" / f"official-{title_raw}-guidance.md"
    _write(refs_path, _refs_stub(title, tech))

    # Codex interface metadata (agent parity: every skill ships both)
    yaml_path = skill_dir / "agents" / "openai.yaml"
    _write(yaml_path, (
        "interface:\n"
        f'  display_name: "{title}"\n'
        f'  short_description: "Guidance for production {tech} code"\n'
        f'  default_prompt: "Use ${name} to write or review production {tech} code."\n'
    ))

    print(f"Created: {skill_file.relative_to(REPO_ROOT)}")
    print(f"Created: {refs_path.relative_to(REPO_ROOT)}")
    print(f"Created: {yaml_path.relative_to(REPO_ROOT)}")
    print()
    print("Next: fill in the SKILL.md placeholders using your research findings.")
    print("Sections to complete:")
    for s in ["## Language And API Choices", "## Module And Design Patterns",
              "## Error Handling", "## Concurrency", "## Environments",
              "## Testing Expectations", "## Review Checklist"]:
        print(f"  {s}")
    print()
    print(f"When done: python skills/skill-forge/scripts/skill_forge.py validate {name}")
    print(f"Then:      python skills/skill-forge/scripts/skill_forge.py register {name}")
    return 0


def _build_scaffold(name: str, title: str, tech: str) -> str:
    return f"""\
---
name: {name}
description: "Apply this skill when writing, reviewing, or refactoring {tech} code. \
Use it to enforce idiomatic {tech} usage, <!-- key properties -->."
---

# {title}

<!-- One sentence: what this skill keeps under control and why it matters. -->

## Default Approach

1. Read the surrounding code first and follow the repo's existing style,
   package layout, and naming conventions.
2. Prefer the simplest design that keeps data flow explicit and easy to test.
3. Optimize for readability and correctness before micro-optimization.

## Language And API Choices

- <!-- Preferred data type / struct / record idiom -->
- <!-- Error type / handling idiom (Result, exception, error code…) -->
- <!-- Standard library preference rule -->
- <!-- Version-specific feature guidance -->
- <!-- Key package / import discipline -->

## Module And Design Patterns

- <!-- Package / module structure rule -->
- <!-- Composition vs. inheritance stance -->
- <!-- Interface / abstraction discipline -->
- <!-- Constructor / initializer discipline -->
- <!-- State and mutability policy -->

## Error Handling And Safety

- <!-- How to create and propagate errors -->
- <!-- When to abort vs. return error -->
- <!-- Resource cleanup pattern (defer / context / RAII / try-finally) -->
- <!-- Logging vs. error discipline -->

## Concurrency

- <!-- Default sync-first stance -->
- <!-- Preferred concurrency primitive -->
- <!-- Shared-state discipline -->
- <!-- Cancellation / timeout handling -->

## Environments And Toolchain

- <!-- Module / package manager -->
- <!-- Version pinning convention -->
- <!-- Formatter / linter standard -->
- <!-- Build / run command pattern -->

## Testing Expectations

- <!-- Test framework -->
- <!-- Coverage target: public API, edge cases, failure paths -->
- <!-- Isolation rule -->
- <!-- Integration vs. unit boundary -->

## Review Checklist

- Check <!-- language-version compatibility -->.
- Check <!-- common subtle bug: e.g. nil pointer, integer overflow, off-by-one -->.
- Check <!-- resource / memory / goroutine / fd leak surface -->.
- Check error handling completeness.
- Check test coverage of changed behaviour.

## References

- Official docs / spec: `references/official-{re.sub(r"-best-practices$","",name)}-guidance.md`
"""


def _refs_stub(title: str, tech: str) -> str:
    return f"""\
# {title} — Official Guidance

Source cards collected via `deep-research` (see `skills/deep-research/SKILL.md`).

## Sources

| # | Title | URL | Trust | Date | Used-for |
|---|---|---|---|---|---|
| 1 | <!-- official docs --> | <!-- url --> | T1 ★★★ | {_now_date()} | general |

## Key Findings

- <!-- finding from research, with source ref -->

---
*Add more source cards with:*
```
python skills/deep-research/scripts/knowledge_library.py store \\
  --topic "{tech} best practices" --finding "..." --source "..." --trust T1
```
"""


def cmd_validate(a: argparse.Namespace) -> int:
    path = _skill_md(a.name)
    if not path.exists():
        print(f"Skill '{a.name}' not found at {path}")
        return 1

    text = _read(path)

    # Vendor skills are external (read-only submodule); they are exempt from the
    # repo's section template and agents/openai.yaml parity check. They only need
    # frontmatter name == dir and a description.
    if _is_vendored(a.name):
        errs: list[str] = []
        nm = re.search(r"^name:\s*(.+?)\s*$", text, re.MULTILINE)
        if not nm:
            errs.append("Missing frontmatter: name")
        elif nm.group(1).strip().strip('"') != a.name:
            errs.append(f"Frontmatter name '{nm.group(1)}' != directory name '{a.name}'")
        if not re.search(r"^description:\s*\S", text, re.MULTILINE):
            errs.append("Missing frontmatter: description")
        if errs:
            print(f"Validation FAILED for vendored skill '{a.name}':")
            for e in errs:
                print(f"  {e}")
            return 1
        print(f"Validation OK: vendored skill '{a.name}' (external; section/yaml checks skipped).")
        return 0

    errors: list[str] = []
    warnings: list[str] = []
    fm = _frontmatter(text)
    body = _body(text)

    # 1. Unfilled placeholders
    fences = _fenced_ranges(text)
    placeholders = [m.group(0) for m in PLACEHOLDER_RE.finditer(text)
                    if not _in_code_span(text, m.start(), m.end(), fences)]
    if placeholders:
        errors.append(f"Unfilled placeholders ({len(placeholders)}):")
        for ph in placeholders[:8]:
            errors.append(f"  {ph[:80]}")
        if len(placeholders) > 8:
            errors.append(f"  ... and {len(placeholders) - 8} more")

    # 2. Frontmatter: spec conformance (agentskills.io/specification)
    name = fm.get("name", "")
    if not name:
        errors.append("Missing frontmatter: name")
    else:
        if not NAME_RE.match(name):
            errors.append(
                f"Frontmatter name '{name}' violates the spec: 1-64 chars, "
                "lowercase a-z/0-9/hyphen, no leading, trailing or doubled hyphen")
        if name != a.name:
            errors.append(f"Frontmatter name '{name}' != directory name '{a.name}' "
                          "(breaks $-invocation, /-invocation and graph tooling)")

    desc = fm.get("description", "")
    if not desc:
        errors.append("Missing frontmatter: description")
    else:
        if len(desc) > MAX_DESCRIPTION_CHARS:
            errors.append(f"description is {len(desc)} chars (spec max "
                          f"{MAX_DESCRIPTION_CHARS})")
        if not re.search(r"\buse (this skill )?(when|for)\b|\bwhen the\b|\buse when\b",
                         desc, re.IGNORECASE):
            warnings.append("description states what the skill does but no explicit "
                            "'Use when ...' trigger - the routing contract is weaker "
                            "for it (see skills/AUTHORING.md)")
        if re.search(r"<[A-Za-z/][^>]*>", desc):
            errors.append("description must not contain XML-like tags "
                          "(<name>): they are stripped or rejected by hosts")
        if re.search(r"^(i |you )", desc, re.IGNORECASE):
            errors.append("description must be third person, not 'I ...' / 'You ...' "
                          "(it is injected into the system prompt)")

    compat = fm.get("compatibility", "")
    if compat and len(compat) > MAX_COMPATIBILITY_CHARS:
        errors.append(f"compatibility is {len(compat)} chars (spec max "
                      f"{MAX_COMPATIBILITY_CHARS})")

    top_level = {k for k in fm if "." not in k}
    unknown = sorted(top_level - SPEC_KEYS - HOST_KEYS)
    if unknown:
        errors.append(f"Unknown frontmatter key(s): {', '.join(unknown)}. "
                      f"Spec keys: {', '.join(sorted(SPEC_KEYS))}")
    host_used = sorted(top_level & HOST_KEYS)
    if host_used:
        warnings.append(f"Host-specific frontmatter in use ({', '.join(host_used)}): "
                        "other agents ignore these - never make them load-bearing "
                        "(see skills/AGENT-COMPAT.md)")

    # 3. Section gate, selected by metadata.kind
    kind = fm.get("metadata.kind", "")
    if not kind:
        kind = DEFAULT_KIND
        warnings.append(f"No metadata.kind declared; validating as '{DEFAULT_KIND}'. "
                        f"Declare one of: {', '.join(sorted(SECTION_RULES))}")
    elif kind not in SECTION_RULES:
        errors.append(f"metadata.kind '{kind}' is unknown. "
                      f"Use one of: {', '.join(sorted(SECTION_RULES))}")
        kind = DEFAULT_KIND

    if kind == "toolkit" and not compat:
        errors.append("kind 'toolkit' wraps an external tool: declare the "
                      "environment requirement in the `compatibility` frontmatter key")

    h2s = re.findall(r"^##\s+.+$", body, re.MULTILINE)
    if len(h2s) < MIN_H2_COUNT:
        errors.append(f"Too few H2 sections: {len(h2s)} (need >= {MIN_H2_COUNT})")
    has_numbered_steps = bool(re.search(r"^\s*1\.\s+\S", body, re.MULTILINE))
    for label, pattern in SECTION_RULES[kind]:
        if any(re.search(pattern, h, re.IGNORECASE) for h in h2s):
            continue
        # A numbered procedure is an actionable section whatever its heading is
        # called ("Writing a spec", "Capture", ...); a boundary section is not
        # satisfiable that way and must be named.
        if label is _ACTIONABLE[0] and has_numbered_steps:
            continue
        errors.append(f"Missing section for kind '{kind}': {label}")

    # 4. Body budget (spec: under 500 lines; this repo targets 150)
    body_lines = len(body.splitlines())
    if body_lines > MAX_BODY_LINES:
        errors.append(f"Body is {body_lines} lines (spec ceiling {MAX_BODY_LINES}) - "
                      "move detail into references/")
    elif body_lines > SOFT_BODY_LINES:
        warnings.append(f"Body is {body_lines} lines (repo target {SOFT_BODY_LINES}) - "
                        "consider moving detail into references/")

    # 5. Links: must resolve, and stay one level deep from SKILL.md
    body_fences = _fenced_ranges(body)
    for m in re.finditer(r"\]\((?!https?:|#)([^)]+)\)", body):
        target = m.group(1).split("#", 1)[0].strip()
        if not target or target.startswith("../"):
            continue          # cross-skill pointers are navigation, not disclosure
        if re.search(r"[*{<]", target):
            continue          # a glob or a placeholder inside a template
        if _in_code_span(body, m.start(), m.end(), body_fences):
            continue          # a link shown as example markup, not a real reference
        if "\\" in target:
            errors.append(f"Windows-style path in link: {target} (use forward slashes)")
        if not (_skill_dir(a.name) / target).exists():
            errors.append(f"Broken reference link: {target}")
        elif target.count("/") > 1:
            warnings.append(f"Reference nested more than one level: {target} "
                            "(agents partially read deep chains)")

    # 6. Agent parity: Codex interface metadata
    if not (_skill_dir(a.name) / "agents" / "openai.yaml").exists():
        errors.append("Missing agents/openai.yaml (Codex interface metadata; "
                      "see skills/AUTHORING.md)")

    for w in warnings:
        print(f"  warning: {w}")

    if errors:
        print(f"Validation FAILED for '{a.name}':")
        for e in errors:
            print(f"  {e}")
        return 1

    print(f"Validation OK: '{a.name}' is ready to register.")
    return 0


def cmd_register(a: argparse.Namespace) -> int:
    name = a.name.strip()
    path = _skill_md(name)
    if not path.exists():
        print(f"Skill '{name}' not found. Run scaffold first.")
        return 1

    # Validate first (soft warning, not hard block unless --strict)
    text = _read(path)
    placeholders = PLACEHOLDER_RE.findall(text)
    if placeholders and not a.force:
        print(f"Warning: {len(placeholders)} unfilled placeholder(s) in SKILL.md.")
        print("Run `validate` to see them, or `register --force` to skip this check.")
        return 1

    # Extract metadata from SKILL.md
    nm = re.search(r"^name:\s*(.+?)\s*$", text, re.MULTILINE)
    skill_name = nm.group(1).strip().strip('"') if nm else name
    desc_m = re.search(r"^description:\s*\"?(.+?)\"?\s*$", text, re.MULTILINE)
    description = desc_m.group(1).strip().strip('"') if desc_m else skill_name
    h1 = re.search(r"^#\s+(.+)$", text, re.MULTILINE)
    title = h1.group(1).strip() if h1 else skill_name

    # Derive intent line
    tech_raw = re.sub(r"-best-practices$", "", name)
    intent = a.intent or f"{tech_raw.replace('-', ' ').title()} implementation"

    changed: list[str] = []

    # 1 — ROUTER.md: insert into Primary Intent table
    if _register_in_router(name, skill_name, intent):
        changed.append("ROUTER.md")

    # 2 — rebuild knowledge-graph cache
    if not a.no_graph:
        try:
            sys.path.insert(0, str(SKILLS_ROOT / "knowledge-graph" / "scripts"))
            from graph_build import load_graph  # type: ignore
            g = load_graph(no_cache=True)
            changed.append(f"knowledge-graph ({len(g.nodes)} nodes)")
        except Exception as exc:
            print(f"Warning: could not rebuild knowledge-graph: {exc}")

    if changed:
        print(f"Registered '{skill_name}':")
        for c in changed:
            print(f"  updated {c}")
    else:
        print(f"'{skill_name}' already registered in all targets.")

    print()
    print("Next steps:")
    print(f"  git add skills/{name}/ skills/ROUTER.md")
    print(f"  git commit -m 'feat: add {skill_name} skill'")
    print(f"  # Now use: activate skill '{skill_name}' in your session")
    return 0


# --- Registration helpers --------------------------------------------------

def _insert_after_pattern(text: str, pattern: str, new_row: str) -> tuple[str, bool]:
    """Insert new_row after the LAST line matching pattern. Returns (new_text, changed)."""
    lines = text.splitlines(keepends=True)
    last_match = -1
    for i, line in enumerate(lines):
        if re.search(pattern, line):
            last_match = i
    if last_match == -1:
        return text, False
    lines.insert(last_match + 1, new_row + "\n")
    return "".join(lines), True


def _already_has(text: str, skill_name: str) -> bool:
    return f"`{skill_name}`" in text or f"[`{skill_name}`]" in text


def _register_in_router(dir_name: str, skill_name: str, intent: str) -> bool:
    text = _read(ROUTER_MD)
    if _already_has(text, skill_name):
        return False
    row = f"| {intent} | `{skill_name}` |"
    text, ok = _insert_after_pattern(
        text,
        r"^\|.*\| `refactoring` \|$",
        row,
    )
    if ok:
        _write(ROUTER_MD, text)
    return ok


# ---------------------------------------------------------------------------
# Vendor skills (external skills surfaced via git submodules)
# ---------------------------------------------------------------------------
#
# Vendor skills live in a git submodule. Two upstream layouts are supported:
#   dir  : <submodule>/<skills_root>/<name>/SKILL.md   (one dir per skill)
#   flat : <submodule>/<skills_root>/<name>.md          (Claude Code flat files)
# Each is surfaced into skills/<name>/SKILL.md so the standard skills/*/SKILL.md
# discovery (agents + graph) finds it unchanged. dir -> directory junction
# (Windows; no admin) / symlink (POSIX), live. flat -> per-skill dir whose
# SKILL.md is a symlink (POSIX, live) or a copy (Windows, point-in-time).
# All surfaces are gitignored (managed block) and regenerated by `vendor link`.

def _parse_vendors() -> list[dict]:
    """Parse skills/VENDOR.md: rows whose first cell starts with 'vendor/'.

    Columns: path | upstream | commit | tree-parent | skills_root | layout
    (skills_root defaults to 'skills', layout to 'dir' for back-compat).
    """
    text = _read(VENDOR_MD)
    vendors: list[dict] = []
    for line in text.splitlines():
        s = line.strip()
        if not s.startswith("|") or "---" in s or "Submodule path" in s:
            continue
        cells = [c.strip().strip("`").strip() for c in s.strip("|").split("|")]
        if len(cells) >= 4 and cells[0].startswith("vendor/"):
            vendors.append({
                "path": cells[0], "upstream": cells[1], "commit": cells[2],
                "parent": cells[3],
                "skills_root": cells[4] if len(cells) > 4 and cells[4] else "skills",
                "layout": cells[5] if len(cells) > 5 and cells[5] in ("dir", "flat") else "dir",
            })
    return vendors


def _skills_root(vendor: dict) -> Path:
    return REPO_ROOT / vendor["path"] / vendor.get("skills_root", "skills")


def _layout(vendor: dict) -> str:
    return vendor.get("layout", "dir")


def _submodule_checked_out(vendor: dict) -> bool:
    return _skills_root(vendor).is_dir()


def _vendor_skill_names(vendor: dict) -> list[str]:
    """Auto-discover skill names under the vendor's skills root."""
    root = _skills_root(vendor)
    if not root.is_dir():
        return []
    if _layout(vendor) == "flat":
        names = []
        for p in sorted(root.glob("*.md")):
            if re.search(r"^name:\s*\S", _read(p), re.MULTILINE):
                names.append(p.stem)
        return names
    return sorted(p.parent.name for p in root.glob("*/SKILL.md"))


def _vendor_skill_source(vendor: dict, name: str) -> Path:
    """Filesystem path of the upstream skill content for `name`."""
    root = _skills_root(vendor)
    if _layout(vendor) == "flat":
        return root / f"{name}.md"
    return root / name / "SKILL.md"


def _all_vendor_skill_names() -> list[str]:
    return sorted({n for v in _parse_vendors() if _submodule_checked_out(v)
                   for n in _vendor_skill_names(v)})


def _is_vendored(name: str) -> bool:
    return name in _all_vendor_skill_names()


def _is_linklike(p: Path) -> bool:
    """True if p is a symlink or a Windows directory junction (a surface link)."""
    try:
        return p.is_symlink() or (os.name == "nt" and p.is_junction())
    except OSError:
        return False


def _make_dir_link(link: Path, target: Path) -> None:
    """Create a directory junction (Windows) or symlink (POSIX) at link -> target."""
    if os.name == "nt":
        subprocess.run(["cmd", "/c", "mklink", "/J", str(link), str(target.resolve())],
                       check=True, capture_output=True)
    else:
        os.symlink(target.resolve(), link)


def _remove_link(link: Path) -> None:
    """Remove a surface link only (never recurses into the target it points at)."""
    if os.name == "nt":
        # `rmdir` on a junction removes the reparse point, not the target contents.
        subprocess.run(["cmd", "/c", "rmdir", str(link)], check=True, capture_output=True)
    else:
        link.unlink()


def _managed_names(text: str) -> set[str]:
    """Skill names currently listed in the managed .gitignore block."""
    if VENDOR_GI_BEGIN not in text or VENDOR_GI_END not in text:
        return set()
    block = text.split(VENDOR_GI_BEGIN, 1)[1].split(VENDOR_GI_END, 1)[0]
    return set(re.findall(r"^/skills/([a-z0-9][a-z0-9-]+)/?$", block, re.MULTILINE))


def _gitignore_block(names: list[str]) -> str:
    lines = [VENDOR_GI_BEGIN,
             "# Vendored skill surfaces - regenerated by `skill_forge.py vendor link`."]
    for n in sorted(names):
        lines.append(f"/skills/{n}")
    lines.append(VENDOR_GI_END)
    return "\n".join(lines)


def _update_gitignore(names: list[str]) -> bool:
    """Insert/replace the managed vendor block in .gitignore. Returns changed?."""
    text = _read(GITIGNORE)
    block = _gitignore_block(names)
    if VENDOR_GI_BEGIN in text and VENDOR_GI_END in text:
        pre = text.split(VENDOR_GI_BEGIN, 1)[0]
        post = text.split(VENDOR_GI_END, 1)[1]
        new = pre + block + post
    else:
        if text and not text.endswith("\n"):
            text += "\n"
        new = text + block + "\n"
    if new != text:
        _write(GITIGNORE, new)
        return True
    return False


def _surfaced(name: str) -> bool:
    """True if a surface for `name` currently exists at skills/<name>."""
    d = SKILLS_ROOT / name
    return (d.is_dir() and _is_linklike(d)) or (d / "SKILL.md").exists()


def _write_flat_skillmd(skill_md: Path, src: Path) -> None:
    """Write skills/<name>/SKILL.md for a flat-layout skill.

    POSIX: symlink to the upstream file (live). Windows: copy (point-in-time,
    since file symlinks need elevation); falls back to copy on POSIX too.
    """
    if os.name != "nt":
        try:
            if skill_md.is_symlink() or skill_md.exists():
                skill_md.unlink()
            os.symlink(src.resolve(), skill_md)
            return
        except OSError:
            pass
    _write(skill_md, _read(src))


def _create_surface(vendor: dict, name: str) -> None:
    """Create (or refresh) the skills/<name> surface for one vendor skill."""
    link = SKILLS_ROOT / name
    src = _vendor_skill_source(vendor, name)
    if _layout(vendor) == "dir":
        if _is_linklike(link):
            return  # live junction/symlink; nothing to do
        _make_dir_link(link, _skills_root(vendor) / name)
    else:  # flat
        if _is_linklike(link):
            _remove_link(link)  # stray dir-link where a flat dir is expected
        link.mkdir(parents=True, exist_ok=True)
        _write_flat_skillmd(link / "SKILL.md", src)


def cmd_vendor_link(_a: argparse.Namespace) -> int:
    vendors = _parse_vendors()
    if not vendors:
        print("No vendors registered in skills/VENDOR.md")
        return 1

    old_managed = _managed_names(_read(GITIGNORE))
    created, refreshed, present, skipped, errors = [], [], [], [], []
    for v in vendors:
        if not _submodule_checked_out(v):
            errors.append(f"{v['path']}: submodule not checked out "
                          f"(run `git submodule update --init`)")
            continue
        for name in _vendor_skill_names(v):
            link = SKILLS_ROOT / name
            ours = name in old_managed
            if _layout(v) == "dir":
                if _is_linklike(link):
                    present.append(name)
                    continue
                if link.exists():  # real dir blocking the surface
                    skipped.append(f"skills/{name} (real dir blocks surface - collision)")
                    continue
                _create_surface(v, name)
                created.append(name)
            else:  # flat: always refresh our surface; refuse to clobber a real skill
                if link.exists() and not ours:
                    skipped.append(f"skills/{name} (real skill blocks surface - collision)")
                    continue
                if ours and link.exists():
                    _create_surface(v, name)
                    refreshed.append(name)
                else:
                    _create_surface(v, name)
                    created.append(name)

    gi_changed = _update_gitignore(_all_vendor_skill_names())

    print("Vendor link summary:")
    print(f"  created   : {len(created)}" + (f" -> {', '.join(created)}" if created else ""))
    print(f"  refreshed : {len(refreshed)}" + (f" -> {', '.join(refreshed)}" if refreshed else ""))
    print(f"  present   : {len(present)}" + (f" -> {', '.join(present)}" if present else ""))
    print(f"  skipped   : {len(skipped)}" + (f" -> {', '.join(skipped)}" if skipped else ""))
    print(f"  errors    : {len(errors)}" + (f" -> {', '.join(errors)}" if errors else ""))
    if gi_changed:
        print("  updated   : .gitignore (managed vendor block)")
    if os.name == "nt" and any(_layout(v) == "flat" for v in vendors):
        print("  note      : flat-layout surfaces are copies on Windows - "
              "re-run `vendor link` after an upstream bump to refresh.")
    return 1 if errors else 0


def cmd_vendor_unlink(_a: argparse.Namespace) -> int:
    names = sorted(_managed_names(_read(GITIGNORE)))
    removed = []
    for name in names:
        d = SKILLS_ROOT / name
        if _is_linklike(d):
            _remove_link(d)
            removed.append(name)
        elif d.exists():
            shutil.rmtree(d)  # flat-layout surface (real dir we generated)
            removed.append(name)
    _update_gitignore([])
    print(f"Removed {len(removed)} surface(s)" +
          (f": {', '.join(removed)}" if removed else ""))
    print("Submodules under vendor/ are untouched.")
    return 0


def cmd_vendor_status(_a: argparse.Namespace) -> int:
    vendors = _parse_vendors()
    if not vendors:
        print("No vendors registered in skills/VENDOR.md")
        return 1
    healthy = True
    for v in vendors:
        checked = _submodule_checked_out(v)
        print(f"[{v['path']}] {v['upstream']} (commit {v['commit']}, "
              f"parent: {v['parent']}, layout: {_layout(v)})")
        print(f"  submodule: {'checked out' if checked else 'MISSING - run git submodule update --init'}")
        if not checked:
            healthy = False
            continue
        for name in _vendor_skill_names(v):
            d = SKILLS_ROOT / name
            if _surfaced(name):
                tag = "surfaced"
            elif d.exists():
                tag = "COLLISION (real dir, not our surface)"
                healthy = False
            else:
                tag = "NOT LINKED (run: skill_forge.py vendor link)"
                healthy = False
            print(f"    {name:<34} {tag}")
    return 0 if healthy else 1


def cmd_vendor_list(_a: argparse.Namespace) -> int:
    vendors = _parse_vendors()
    if not vendors:
        print("No vendors registered in skills/VENDOR.md")
        return 0
    for v in vendors:
        print(f"[{v['path']}] parent: {v['parent']}  layout: {_layout(v)}  "
              f"upstream: {v['upstream']}")
        if not _submodule_checked_out(v):
            print("    (submodule not checked out)")
            continue
        for name in _vendor_skill_names(v):
            tag = "surfaced" if _surfaced(name) else "not surfaced"
            print(f"    {name:<34} {tag}")
    return 0


# ---------------------------------------------------------------------------
# Agent discovery surfaces (Claude Code / Codex / GLM harnesses)
# ---------------------------------------------------------------------------

AGENTS_GI_BEGIN = "# >>> managed by skill_forge.py agents >>> (do not edit)"
AGENTS_GI_END = "# <<< managed by skill_forge.py agents <<<"

# Every harness in this list discovers skills as <dir>/<name>/SKILL.md.
# Claude Code reads .claude/skills; Codex reads .agents/skills. GLM coding
# agents run on an Anthropic-compatible harness (Claude Code, OpenCode,
# OpenClaw), so they read the .claude surface - no third path is needed.
AGENT_SURFACES = [
    (".claude/skills", "Claude Code, GLM coding agents, OpenCode, OpenClaw"),
    (".agents/skills", "Codex"),
]

CLAUDE_MD_POINTER = """# Project agent instructions

Claude Code loads this file; every other agent loads `AGENTS.md`. Both point at
the same contract - read [AGENTS.md](AGENTS.md).

Skills are surfaced into `.claude/skills/` by
`python3 agents-workflow/skills/skill-forge/scripts/skill_forge.py agents link`.
Agent compatibility rules: `agents-workflow/skills/AGENT-COMPAT.md`.
"""


def _project_root() -> Path:
    """The project that hosts this bundle (the bundle itself if standalone)."""
    if REPO_ROOT.name == "agents-workflow" and REPO_ROOT.parent.exists():
        return REPO_ROOT.parent
    return REPO_ROOT


def _agents_gitignore_block() -> str:
    lines = [AGENTS_GI_BEGIN,
             "# Agent skill-discovery surfaces - regenerated by "
             "`skill_forge.py agents link`."]
    for rel, _who in AGENT_SURFACES:
        lines.append(f"/{rel}")
    lines.append(AGENTS_GI_END)
    return "\n".join(lines)


def _update_agents_gitignore(root: Path) -> bool:
    gi = root / ".gitignore"
    text = _read(gi) if gi.exists() else ""
    blk = _agents_gitignore_block()
    if AGENTS_GI_BEGIN in text and AGENTS_GI_END in text:
        new = (text.split(AGENTS_GI_BEGIN, 1)[0] + blk
               + text.split(AGENTS_GI_END, 1)[1])
    else:
        if text and not text.endswith("\n"):
            text += "\n"
        new = text + blk + "\n"
    if new != text:
        _write(gi, new)
        return True
    return False


def cmd_agents_link(a: argparse.Namespace) -> int:
    root = Path(a.project_root).resolve() if a.project_root else _project_root()
    if not root.is_dir():
        print(f"Project root not found: {root}")
        return 1

    changed = False
    for rel, who in AGENT_SURFACES:
        link = root / rel
        link.parent.mkdir(parents=True, exist_ok=True)
        if _is_linklike(link):
            if link.resolve() == SKILLS_ROOT.resolve():
                print(f"  ok       {rel:<16} -> skills/   ({who})")
                continue
            _remove_link(link)
        elif link.exists():
            print(f"  SKIPPED  {rel:<16} exists and is a real directory, not a link. "
                  "Move or merge it, then re-run.")
            continue
        _make_dir_link(link, SKILLS_ROOT)
        changed = True
        print(f"  linked   {rel:<16} -> skills/   ({who})")

    claude_md = root / "CLAUDE.md"
    if not claude_md.exists():
        _write(claude_md, CLAUDE_MD_POINTER)
        changed = True
        print("  created  CLAUDE.md       (Claude Code loads this, not AGENTS.md)")
    else:
        print("  ok       CLAUDE.md")

    if _update_agents_gitignore(root):
        changed = True
        print("  updated  .gitignore     (surfaces stay local-only)")

    print(f"\nSkills surfaced from {SKILLS_ROOT} into {root}.")
    if not changed:
        print("Nothing to do - all surfaces were already in place.")
    return 0


def cmd_agents_unlink(a: argparse.Namespace) -> int:
    root = Path(a.project_root).resolve() if a.project_root else _project_root()
    for rel, _who in AGENT_SURFACES:
        link = root / rel
        if _is_linklike(link):
            _remove_link(link)
            print(f"  removed  {rel}")
        else:
            print(f"  absent   {rel}")
    print("CLAUDE.md left in place (it is authored content, not a generated surface).")
    return 0


def cmd_agents_status(a: argparse.Namespace) -> int:
    root = Path(a.project_root).resolve() if a.project_root else _project_root()
    print(f"Project root: {root}")
    print(f"Skills root:  {SKILLS_ROOT}")
    rc = 0
    for rel, who in AGENT_SURFACES:
        link = root / rel
        if _is_linklike(link) and link.resolve() == SKILLS_ROOT.resolve():
            state = "linked"
        elif link.exists():
            state = "BLOCKED (real directory)"
            rc = 1
        else:
            state = "MISSING"
            rc = 1
        print(f"  {rel:<16} {state:<26} {who}")
    print(f"  {'CLAUDE.md':<16} "
          f"{'present' if (root / 'CLAUDE.md').exists() else 'MISSING':<26} Claude Code entry point")
    if not (root / "CLAUDE.md").exists():
        rc = 1
    if rc:
        print("\nRun `skill_forge.py agents link` to create the missing surfaces.")
    return rc


# ---------------------------------------------------------------------------
# CLI
# ---------------------------------------------------------------------------

def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(
        description="skill-forge: create and register domain best-practices skills",
        formatter_class=argparse.RawDescriptionHelpFormatter,
        epilog="""
Examples:
  skill_forge.py check Go
  skill_forge.py scaffold go-best-practices
  skill_forge.py validate go-best-practices
  skill_forge.py register go-best-practices --intent "Go implementation"
  skill_forge.py list
""",
    )
    sub = ap.add_subparsers(dest="cmd", required=True)

    p = sub.add_parser("check", help="check if a skill exists for a technology")
    p.add_argument("tech", help="technology name (e.g. 'Go', 'Rust', 'TypeScript')")
    p.set_defaults(fn=cmd_check)

    sub.add_parser("list", help="list all registered skills").set_defaults(fn=cmd_list)

    p = sub.add_parser("scaffold", help="create skill directory and SKILL.md template")
    p.add_argument("name", help="skill directory name (e.g. go-best-practices)")
    p.set_defaults(fn=cmd_scaffold)

    p = sub.add_parser("validate", help="validate SKILL.md has no unfilled placeholders")
    p.add_argument("name")
    p.set_defaults(fn=cmd_validate)

    p = sub.add_parser("register",
                        help="wire a completed skill into ROUTER.md and rebuild the graph")
    p.add_argument("name", help="skill directory name")
    p.add_argument("--intent", default="",
                   help="intent phrase for router table (default: '<Tech> implementation')")
    p.add_argument("--force", action="store_true",
                   help="register even if SKILL.md still has unfilled placeholders")
    p.add_argument("--no-graph", action="store_true",
                   help="skip knowledge-graph cache rebuild")
    p.set_defaults(fn=cmd_register)

    vp = sub.add_parser("vendor",
                        help="manage external skills vendored as git submodules")
    vsub = vp.add_subparsers(dest="vendor_action", required=True)
    vsub.add_parser("list", help="show vendored skills and link status").set_defaults(
        fn=cmd_vendor_list)
    vsub.add_parser("link", help="surface vendor skills into skills/").set_defaults(
        fn=cmd_vendor_link)
    vsub.add_parser("unlink", help="remove the surface links (keep submodules)").set_defaults(
        fn=cmd_vendor_unlink)
    vsub.add_parser("status", help="submodule + link health check").set_defaults(
        fn=cmd_vendor_status)

    gp = sub.add_parser(
        "agents",
        help="surface skills/ where Claude Code, Codex and GLM agents discover them")
    gp.add_argument("--project-root", default="",
                    help="project that hosts the bundle (default: the bundle's parent)")
    gsub = gp.add_subparsers(dest="agents_action", required=True)
    for act, fn, helptext in (
        ("link", cmd_agents_link, "create .claude/skills, .agents/skills and CLAUDE.md"),
        ("unlink", cmd_agents_unlink, "remove the discovery surfaces"),
        ("status", cmd_agents_status, "report which surfaces exist"),
    ):
        sp = gsub.add_parser(act, help=helptext)
        sp.add_argument("--project-root", default="",
                        help="project that hosts the bundle")
        sp.set_defaults(fn=fn)

    args = ap.parse_args(argv)
    return args.fn(args)


if __name__ == "__main__":
    raise SystemExit(main())
