# Skills Router

The primary routing mechanism is each skill's frontmatter `description`. Skills
are discoverable only after the bundle is surfaced into the host paths:

```bash
python3 agents-workflow/maintenance/skill-forge/scripts/skill_forge.py agents link
```

This links `.claude/skills/` (Claude Code, GLM agents, OpenCode, OpenClaw) and
`.agents/skills/` (Codex). Host support matrix: [`AGENT-COMPAT.md`](AGENT-COMPAT.md).
This table is the authored intent index used by the maintenance knowledge graph.

## Primary Intent -> Skill

### Software craft (hub: `software-craft`)
| Intent | Primary skill |
|---|---|
| Cross-language principles (SOLID/KISS/DRY), error strategy, testing discipline | `software-craft` |
| Kotlin/JVM, Android, server, library, multiplatform, coroutines, Flow, interop | `kotlin-best-practices` |
| Compiler/interpreter frontend, ANTLR4 `.g4`, lexer/parser, semantics, AST/IR/CFG/SSA, lowering | `compiler-engineering` |
| Review a diff/PR or deep module audit | `code-review` |
| Structural cleanup without behavior change | `refactoring` |

### Embedded / real-time
No firmware-specific skill is installed. Use `deep-research` for hardware and
protocol evidence, `software-craft` for general implementation principles.

### Specs & research
| Intent | Primary skill |
|---|---|
| Options/tradeoffs before coding | `brainstorming` |
| Evidence from docs/web | `deep-research` |
| Write/review/index implementation specs and language extension proposals | `spec-workflow` |

### Delivery
| Intent | Primary skill |
|---|---|
| Git, commits, branches, conflicts, PRs, GitHub mechanics | `git-workflow` |
| Capture/execute/report a **GitHub issue** FSM | `issue-workflow` (opt-in) |

### Process & knowledge
| Intent | Primary skill |
|---|---|
| Session memory: record/resume task state | `agent-memory` |

`issue-workflow` is used only when the user explicitly asks to work with a GitHub
issue or its `status:*` labels. A local branch/task file does not require it.

## Optional and maintenance

These are not part of normal routing and are not discovered by default:

- `agents-workflow/optional/document-intelligence/` - PDF/DOCX/XLSX/OCR
  extraction. Read its `SKILL.md` only when the built-in file reader is not
  enough.
- `agents-workflow/maintenance/skill-forge/` - create/validate/register skills
  and refresh discovery links.
- `agents-workflow/maintenance/knowledge-graph/` - build/query the local graph.

## Stop Rules
- Do not load a skill merely because it appears in a table; load it when its
  description matches the task.
- Tiny obvious task (single typo/comment): do it directly; no spec or memory.
- Task affects behavior or multiple modules: use `spec-workflow` when a durable
  contract helps.
- Any `specs/` change: add the changelog entry to the changed spec in the same
  commit and regenerate `specs/INDEX.md` locally.
- High-impact change: `code-review` self-check before delivering.
- A GitHub issue is optional; do not invent one for local work.

## Recommended Combinations (not mandatory)
- Non-trivial implementation: domain skill + `spec-workflow`; add
  `agent-memory` when the work must survive a resume, and `git-workflow` for
  branch/commit/PR mechanics.
- Research-first implementation: `deep-research` + domain skill +
  `spec-workflow`.
- Review-only: `code-review`; add `git-workflow` only when GitHub operations are
  involved.
- GitHub issue FSM: `issue-workflow` + `git-workflow`.

## Skill Kinds

Every authored skill declares `metadata.kind`; it selects the section gate that
`skill_forge.py validate` applies and mirrors the tree in [`TREE.md`](TREE.md).

| Kind | Meaning | Skills |
|---|---|---|
| `discipline` | Hub carrying cross-cutting knowledge, routes to branches | `software-craft` |
| `technology` | Language/framework branch | `kotlin-best-practices`, `compiler-engineering` |
| `process` | A procedure plus the rules that bound it | `agent-memory`, `spec-workflow`, `brainstorming`, `deep-research`, `issue-workflow`, `git-workflow`, `code-review`, `refactoring` |
| `toolkit` | Wraps an external tool or format | none routed |

## Tool-Heavy Skills
- `agent-memory`: `python3 agents-workflow/skills/agent-memory/scripts/repo_search.py ...`
- `deep-research`: `python3 agents-workflow/skills/deep-research/scripts/deep_research.py ...`
- `git-workflow`: `git ...`, `gh ...`
- Maintenance graph: `python3 agents-workflow/maintenance/knowledge-graph/scripts/graph_query.py ...`
- Maintenance skill tooling: `python3 agents-workflow/maintenance/skill-forge/scripts/skill_forge.py ...`
