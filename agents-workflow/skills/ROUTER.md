# Skills Router

The primary routing mechanism is each skill's frontmatter `description` - the
agent selects skills from those. Descriptions only route once the skills are
**discoverable**: run `skill_forge.py agents link` once per clone to surface the
bundle into `.claude/skills/` (Claude Code, GLM coding agents, OpenCode,
OpenClaw) and `.agents/skills/` (Codex). Host support matrix:
[`AGENT-COMPAT.md`](AGENT-COMPAT.md). This table is the authored intent index; the
`knowledge-graph` parses it for `graph_query.py route "<intent>"`. Skills are
grouped by discipline; the hub of each group carries cross-cutting rules and
routes to its branches. Full tree view: [`TREE.md`](TREE.md).

## Primary Intent -> Skill (grouped by discipline)

### Project (root hub)
| Intent | Primary skill |
|---|---|
| Build/onboard an app; scan a codebase -> nav graph | `project-workflow` |
| Maintain project docs: brief, doc registry, task registry | `project-workflow` |
| Describe behavioral contracts (EARS) / app screens / mechanisms | `project-workflow` |

### UI / UX  (hub: `ui-design`)
| Intent | Primary skill |
|---|---|
| Design/review any UI: usability, accessibility, states, errors, forms | `ui-design` |
| Web animation/motion polish, easing, transitions, component craft | `emil-design-eng` |
| Apple-style fluid/gesture UI, springs, sheets, materials (web) | `apple-design` |
| Review animation/motion code (flag-by-default) | `review-animations` |
| Audit codebase motion -> prioritized, self-contained fix plans | `improve-animations` |
| Find where to add motion (and where not) | `find-animation-opportunities` |
| Name a described motion effect (reverse glossary) | `animation-vocabulary` |
| Pick a frontend library (curated, opinionated list) | `pick-ui-library` |
| Other UI toolkit (Qt/PySide, Swing, web) with no skill yet | `skill-forge` (add as `ui-design` branch) |

The `emil-design-eng`-family rows are **vendor skills** from the
`emilkowalski/skills` git submodule (web-only: CSS/Motion/Framer Motion). They
attach as a branch group under `ui-design`. Surface with
`skill_forge.py vendor link`; see `skills/VENDOR.md`. Settle UX with `ui-design`
first, then apply these for the web motion/polish layer.

### Software craft  (hub: `software-craft`)
| Intent | Primary skill |
|---|---|
| Cross-language principles (SOLID/KISS/DRY), error strategy, testing discipline | `software-craft` |
| Kotlin/JVM, Android, server, library, multiplatform, coroutines, Flow, interop | `kotlin-best-practices` |
| Compiler/interpreter frontend, ANTLR4 `.g4`, lexer/parser, semantics, AST/IR/CFG/SSA, lowering | `compiler-engineering` |
| ANTLR4 grammar ambiguity, lexer modes, SLL/LL prediction, listeners/visitors, error recovery | `compiler-engineering` |
| Review a diff/PR or deep module audit | `code-review` |
| Structural cleanup without behavior change | `refactoring` |

### Embedded / real-time
No firmware-specific skill is installed. Use `deep-research` for hardware and
protocol evidence, `software-craft` for general implementation principles, and
`skill-forge` when a reusable domain skill is needed.

### Specs & research
| Intent | Primary skill |
|---|---|
| Options/tradeoffs before coding | `brainstorming` |
| Evidence from docs/web (lightweight builtin) | `deep-research` |
| Heavy/audited deep-research runs (16-step pipeline, persistent vault) | `hyperresearch` |
| Write/review/index implementation specs | `spec-workflow` |
| Architecture decision records | `adr-audit` |

`hyperresearch` is a **vendor skill** (the `jordan-gibbs/hyperresearch` git
submodule) attached under `deep-research`. It is a router that invokes 18
pipeline-step skills (`hyperresearch-1-decompose` ... `hyperresearch-16-
readability-audit`, plus `1-5-chapter-partition` and `14-5-cite-check`). Use the
builtin `deep-research` for everyday evidence lookups; reach for `hyperresearch`
for large, adversarially-audited, multi-source reports (it needs its vendored
Python package + Claude Code to execute - see `skills/VENDOR.md`).

### Delivery
| Intent | Primary skill |
|---|---|
| Git, commits, branches, conflicts, PRs, GitHub issues | `git-workflow` |
| Capture a task, execute status:todo, or report/show project status by issue FSM labels | `issue-workflow` |

### Process & knowledge (baseline)
| Intent | Primary skill |
|---|---|
| Archive every user message verbatim by local date | `prompt-archive` |
| Session memory: record/resume task state | `agent-memory` |
| Durable topic context in .agents/context | `context-management` |
| Related context across corpora, intent routing, traces | `knowledge-graph` |
| Author, validate, render, compose, or review Graphviz DOT diagrams | `graphviz-tools` |
| Extract/read PDF, DOCX, XLSX, CSV, PPTX, ODT, images, email | `document-intelligence` |
| Create a new technology/toolkit skill | `skill-forge` |

For an unlisted language/toolkit, use `software-craft` for shared principles and
`skill-forge` to add a specialization. `knowledge-graph` retrieves graph data;
`graphviz-tools` owns DOT authoring, layout, validation, and rendering.

## Stop Rules
- Every user message is archived first with `prompt-archive`.
- Tiny obvious task (single typo/comment): `agent-memory` stub only - no
  brainstorming, no deep-research, no spec.
- Task affects multiple modules or behavior: include `spec-workflow`.
- Any `specs/` change: update `specs/spec.md` in the same commit (`spec-workflow`).
- High-impact change: `code-review` self-check before delivering.

## Recommended Combinations
- Non-trivial implementation: `agent-memory` + `issue-workflow` + available domain skill + `spec-workflow` + `git-workflow`
- Research-first implementation: `agent-memory` + `deep-research` + domain skill + `spec-workflow`
- Review-only task: `agent-memory` + `code-review` + `git-workflow`

## Skill Kinds

Every authored skill declares `metadata.kind`; it selects the section gate that
`skill_forge.py validate` applies and mirrors the tree in [`TREE.md`](TREE.md).

| Kind | Meaning | Skills |
|---|---|---|
| `discipline` | Hub carrying cross-cutting knowledge, routes to branches | `project-workflow`, `ui-design`, `software-craft` |
| `technology` | Language/framework branch, scaffolded from the canonical template | `kotlin-best-practices`, `compiler-engineering` |
| `process` | A procedure plus the rules that bound it | `prompt-archive`, `agent-memory`, `context-management`, `spec-workflow`, `brainstorming`, `deep-research`, `adr-audit`, `issue-workflow`, `git-workflow`, `code-review`, `refactoring`, `skill-forge` |
| `toolkit` | Wraps an external tool or format; must declare `compatibility` | `knowledge-graph`, `graphviz-tools`, `document-intelligence` |

## Tool-Heavy Skills
- `prompt-archive`: `python skills/prompt-archive/scripts/archive_prompt.py --input ...`
- `knowledge-graph`: `python skills/knowledge-graph/scripts/graph_query.py ...` (seed/related/path/central/route)
- `agent-memory`: `python skills/agent-memory/scripts/repo_search.py ...`
- `deep-research`: `python skills/deep-research/scripts/deep_research.py ...`
- `document-intelligence`: `pypdf`, `pdfplumber`, `python-docx`, `openpyxl`, `python-pptx`, `markitdown`/`docling`
- `graphviz-tools`: `python skills/graphviz-tools/scripts/gv_render.py ...`
- `git-workflow`: `git ...`, `gh ...`
- `skill-forge`: `python skills/skill-forge/scripts/skill_forge.py ...` (check/scaffold/validate/register, `vendor ...`, `agents ...`)
