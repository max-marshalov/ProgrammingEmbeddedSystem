# Skill Tree

The framework is organized as a tree: **discipline hubs** carry cross-cutting
concepts and route to **toolkit/task skills** (branches). This is a semantic map,
not physical nesting - routed skills are still flat `skills/<name>/SKILL.md`.
Route by frontmatter description; use this map to see which skills belong
together and in what order to apply them.

Companion to `ROUTER.md` (intent -> skill). Authoring the tree: `AUTHORING.md`.
Per-host discovery and portability: `AGENT-COMPAT.md`.

Each skill's place in this tree is machine-readable in its frontmatter:
`metadata.kind` (`discipline` hub / `technology` / `process` / `toolkit`) and
`metadata.hub` (the parent shown below). Keep the two in sync when moving a skill.

```
software-craft [hub] ....... language-independent: SOLID/KISS/DRY, errors, testing, deps
│
├─ kotlin-best-practices .. Kotlin language, API, coroutines, interop, tooling
├─ compiler-engineering ... ANTLR4/frontend, semantics, IR/CFG/SSA, passes, codegen
├─ code-review ............ diff review + deep-audit mode (quality branch)
└─ refactoring ............ structural change, no behavior change (quality branch)

specs & research (group)
├─ spec-workflow .......... write/review/index specs
├─ brainstorming .......... options before coding
└─ deep-research .......... evidence + source cards

delivery (group)
├─ issue-workflow ......... GitHub issue FSM (opt-in)
└─ git-workflow ........... git + GitHub mechanics

process & knowledge (group)
└─ agent-memory ........... session state
```

`software-craft` is the root hub: it carries principles inherited by the
language and quality branches. There is no project-lifecycle hub; project work
is handled by the task/spec workflow the user actually requests.

**Hub vs group:** a `[hub]` skill has a real `SKILL.md` with inheritable
cross-cutting content. A *group* is just a routing category in `ROUTER.md`; its
skills stand alone. Add a hub only when several skills share a body of
knowledge - not to make the diagram symmetric.

## How to use the tree

- **Start at the hub** when a task is broad ("design this module" ->
  `software-craft`). The hub sets cross-cutting rules and points to the right
  branch.
- **Go straight to a branch** for a specific task (review a diff ->
  `code-review`).
- **Apply hub + branch together** for implementation code: `software-craft`
  decides the principles, the language skill implements them; record behavior
  in a spec when it changes.
- **Extend the tree** with `agents-workflow/maintenance/skill-forge/` only when
  a reusable specialization is actually needed.

## Outside the routed tree

- `agents-workflow/optional/document-intelligence/` - document extraction,
  loaded explicitly when needed.
- `agents-workflow/maintenance/skill-forge/` - skill authoring and discovery.
- `agents-workflow/maintenance/knowledge-graph/` - local graph build/query.

## Parent/branch edges in the knowledge graph

`graph_extract.py` reads `metadata.hub` and emits `part-of` edges. The fallback
list covers Kotlin, compiler, and quality branches under `software-craft`.
