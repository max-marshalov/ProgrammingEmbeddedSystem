# Skill Tree

The framework is organized as a tree: **discipline hubs** (mega-skills) carry
cross-cutting concepts and route to **toolkit/task skills** (branches) that add
specifics. This is a semantic map, not physical nesting - every skill is still a
flat `skills/<name>/SKILL.md` (the agent-skills standard requires it). Route by
frontmatter description; use this map to see which skills belong together and in
what order to apply them.

Companion to `ROUTER.md` (intent -> skill). Authoring the tree: `AUTHORING.md`.
Per-host discovery and portability: `AGENT-COMPAT.md`.

Each skill's place in this tree is machine-readable in its frontmatter:
`metadata.kind` (`discipline` hub / `technology` / `process` / `toolkit`) and
`metadata.hub` (the parent shown below). Keep the two in sync when moving a skill.

Hubs (mega-skills) carry cross-cutting knowledge their branches inherit;
non-hub groups are navigation only (their members are already well-differentiated
skills with no shared body to host).

```
project-workflow ............ ROOT hub: app lifecycle, living docs, code orientation
│
├─ ui-design [hub] .......... UX/UI: heuristics, accessibility (WCAG), states, errors
│   ├─ [vendor] emilkowalski-skills ... web motion/animation polish (git submodule)
│   │   └─ emil-design-eng, apple-design, review-/improve-/find-animations,
│   │      animation-vocabulary, pick-ui-library  (surface via skills/VENDOR.md)
│   └─ [ + future toolkits: Qt/PySide, Swing, web (React/Vue) -> add via skill-forge ]
│
├─ software-craft [hub] ..... language-independent: SOLID/KISS/DRY, errors, testing, deps
│   ├─ kotlin-best-practices .. Kotlin language, API, coroutines, interop, tooling
│   ├─ compiler-engineering ... ANTLR4/frontend, semantics, IR/CFG/SSA, passes, codegen
│   ├─ code-review ............ diff review + deep-audit mode (quality branch)
│   └─ refactoring ............ structural change, no behavior change (quality branch)
│
├─ specs & research (group)
│   ├─ spec-workflow .......... write/review/index specs
│   ├─ brainstorming .......... options before coding
│   ├─ deep-research .......... evidence + source cards
│   │   └─ [vendor] hyperresearch ... 16-step audited deep-research harness (submodule; flat)
│   │      └─ hyperresearch (router) + 18 step skills (hyperresearch-1..16, +1-5, +14-5)
│   └─ adr-audit .............. architecture decision records
│
├─ delivery (group)
│   ├─ issue-workflow ......... capture/execute/report issue FSM
│   └─ git-workflow ........... git + GitHub mechanics and general triage
│
└─ process & knowledge (group, baseline / always available)
    ├─ prompt-archive ......... verbatim daily user-message archive (always)
    ├─ agent-memory ........... session state
    ├─ context-management ..... durable topic context
    ├─ knowledge-graph ........ typed graph over all corpora
    ├─ graphviz-tools ......... DOT authoring, layout, validation, rendering
    ├─ document-intelligence .. extract data from documents
    └─ skill-forge ............ create & register a missing skill (grow the tree)
```

**Hub vs group:** `[hub]` skills have a real SKILL.md with inheritable
cross-cutting content (a branch reads the hub, then adds specifics). A *group* is
just a routing category in `ROUTER.md`; its skills stand alone. Add a hub only
when several skills share a body of knowledge - not to make the diagram
symmetric (empty hubs raise shadowing risk; see `AUTHORING.md`).

## How to use the tree

- **Start at the hub** when a task is broad ("design the settings screen" ->
  `ui-design`; "build this app" -> `project-workflow`). The hub sets the
  cross-cutting rules and points to the right branch.
- **Go straight to a branch** for a specific task (review a diff -> `code-review`).
- **Apply hub + branch together** for UI code: `ui-design` decides UX,
  the toolkit skill implements it; record behavior via `project-workflow`.
- **Grow a branch** with `skill-forge`: a new toolkit (e.g. `pyqt-best-practices`)
  is created as a branch under its hub and cross-linked (parent line in the body
  + row in the hub's "branches" table), not as a floating top-level skill.

## Parent/branch edges in the knowledge-graph

`graph_extract.py` encodes these `part-of` edges so the tree is queryable:
Kotlin, compiler, and quality branches point to `software-craft`; UI and software hubs point to
`project-workflow`. Vendor branches use `VENDOR.md`. Query:
`python skills/knowledge-graph/scripts/graph_query.py neighbors skill:software-craft`.
