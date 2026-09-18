# Routing self-check — researched skills (2026-09-18)

Run after rebuilding the knowledge graph with `--no-code`.

| Prompt | Expected top-1 | Actual top-1 | Result |
|---|---|---|---|
| Implement this Kotlin service with coroutines and a stable public API | `kotlin-best-practices` | `kotlin-best-practices` | PASS |
| Configure the Kotlin compiler options | `kotlin-best-practices` | `kotlin-best-practices` | PASS |
| Build a lexer, precedence parser, typed AST, CFG, and LLVM IR lowering | `compiler-engineering` | `compiler-engineering` | PASS |
| Review this ANTLR4 grammar, lexer modes, error recovery, and visitor-to-AST lowering | `compiler-engineering` | `compiler-engineering` | PASS |
| Find ambiguity and SLL/LL performance problems in these `.g4` rules | `compiler-engineering` | `compiler-engineering` | PASS |
| Render this DOT dependency graph to accessible SVG | `graphviz-tools` | `graphviz-tools` | PASS |
| Review this DOT syntax and choose a Graphviz layout engine | `graphviz-tools` | `graphviz-tools` | PASS |
| Archive every user message verbatim by local date | `prompt-archive` | `prompt-archive` | PASS |
| Capture: create a task for CSV export with a DoD | `issue-workflow` | `issue-workflow` | PASS |
| Issue 42 is status:todo; execute it | `issue-workflow` | `issue-workflow` | PASS |
| Report / show project status | `issue-workflow` | `issue-workflow` | PASS |
| Commit these changes | `git-workflow` | `git-workflow` | PASS |

The router now prints `prompt-archive + agent-memory + context-management` as
the baseline for every intent. The `ROUTER.md` parser was corrected to scan all
grouped intent tables instead of stopping at the first subsection heading.
