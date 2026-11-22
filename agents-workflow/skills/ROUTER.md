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
| Evidence from docs/web | `deep-research` |
| Write/review/index implementation specs and language extension proposals | `spec-workflow` |
| Architecture decision records | `adr-audit` |

`deep-research` is the single research path in this bundle. It verifies a claim
against the source hierarchy in `deep-research/references/sources.md`, records a
source card per finding, and handles conflicting sources inline: surface the
contradiction, cite both, prefer the higher-trust source, and say which is
unresolved. Escalate to `hyperresearch` only if the user asks for it by name -
it is no longer vendored (see `skills/VENDOR.md`).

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
| Extract/read PDF, DOCX, XLSX, CSV, PPTX, ODT, images, email | `document-intelligence` |
| Create a new technology/toolkit skill | `skill-forge` |

For an unlisted language/toolkit, use `software-craft` for shared principles and
`skill-forge` to add a specialization. `knowledge-graph` is bundle
infrastructure rather than a routed intent: it is not a target for user
requests, and it exists to validate this table (`graph_query.py route`) and to
power `skill-forge register`.

## Stop Rules
- Every user message is archived first with `prompt-archive`.
- Tiny obvious task (single typo/comment): `agent-memory` stub only - no
  brainstorming, no deep-research, no spec.
- Task affects multiple modules or behavior: include `spec-workflow`.
- Any `specs/` change: add the changelog entry to the changed spec in the same commit and regenerate `specs/INDEX.md` locally (`spec-workflow`).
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
| `discipline` | Hub carrying cross-cutting knowledge, routes to branches | `project-workflow`, `software-craft` |
| `technology` | Language/framework branch, scaffolded from the canonical template | `kotlin-best-practices`, `compiler-engineering` |
| `process` | A procedure plus the rules that bound it | `prompt-archive`, `agent-memory`, `spec-workflow`, `brainstorming`, `deep-research`, `adr-audit`, `issue-workflow`, `git-workflow`, `code-review`, `refactoring`, `skill-forge` |
| `toolkit` | Wraps an external tool or format; must declare `compatibility` | `knowledge-graph`, `document-intelligence` |

## Tool-Heavy Skills
- `prompt-archive`: `python skills/prompt-archive/scripts/archive_prompt.py --input ...`
- `knowledge-graph` (infrastructure, not routed): `python skills/knowledge-graph/scripts/graph_query.py ...` (route/neighbors/seed/related/path/central), `graph_build.py`
- `agent-memory`: `python skills/agent-memory/scripts/repo_search.py ...`
- `deep-research`: `python skills/deep-research/scripts/deep_research.py ...`
- `document-intelligence`: `pypdf`, `pdfplumber`, `python-docx`, `openpyxl`, `python-pptx`, `markitdown`/`docling`
- `git-workflow`: `git ...`, `gh ...`
- `skill-forge`: `python skills/skill-forge/scripts/skill_forge.py ...` (check/scaffold/validate/register, `vendor ...`, `agents ...`)
