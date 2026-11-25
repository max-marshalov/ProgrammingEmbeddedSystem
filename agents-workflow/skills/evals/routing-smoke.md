# Skill Routing Smoke Tests

Manual checklist: run each prompt in a fresh context (or judge from frontmatter
descriptions alone) and verify the expected skill is selected. Re-run after any
change to skill names or descriptions.

Routing is model-dependent: record the host and exact model for every run, or the
result means nothing (`../AGENT-COMPAT.md`). The routed set is the 11 skills in
`../ROUTER.md`; optional and maintenance tools are outside discovery.

## agent-memory
- Trigger: "Start a repo task and record persistent session notes."
- Trigger: "Resume the latest work from memory and update the session summary."
- Trigger: "Pause here and leave a clean handoff for the next session."
- Near miss: "Explain what memory means in C programming." Expected: no `agent-memory`.

## brainstorming
- Trigger: "Give me several implementation approaches and tradeoffs before coding."
- Trigger: "There are multiple plausible designs here - compare them."
- Trigger: "What is the most conservative option and what is the most aggressive one?"
- Near miss: "Make the obvious typo fix." Expected: no `brainstorming`.

## deep-research
- Trigger: "Research current evidence and recommend the best approach."
- Trigger: "Investigate this STM32/USB behavior using local files and external docs."
- Trigger: "The sources disagree about this - which should I trust?"
- Near miss: "Rename this local variable." Expected: no `deep-research`.

## git-workflow
- Trigger: "Review the current git changes, commit them, and push."
- Trigger: "Create a GitHub PR for this branch."
- Trigger: "Help me resolve these rebase conflicts."
- Near miss: "Explain what git is conceptually." Expected: usually no repo workflow.

## spec-workflow
- Trigger: "Implement a non-trivial feature; write the spec first."
- Trigger: "Review this design doc for implementation readiness."
- Trigger: "I changed two files under specs/ - update the index."
- Near miss: "Fix one spelling mistake." Expected: no full spec.

## code-review
- Trigger: "Review this PR for correctness and risk."
- Trigger: "Do a deep audit of the payments module - we suspect a concurrency bug."
- Trigger: "Check this diff before I commit it."
- Near miss: "Format this file." Expected: no `code-review`.

## issue-workflow (opt-in)
- Trigger: "Capture: create a GitHub issue for adding CSV export with a DoD."
- Trigger: "Issue #42 is in status:todo - execute it."
- Trigger: "Report - show project status by issue labels."
- Near miss: "Commit these changes on a local branch." Expected: `git-workflow`, no `issue-workflow`.

## kotlin-best-practices
- Trigger: "Implement this Kotlin service with coroutines and a stable public API."
- Trigger: "Review this Kotlin/JVM module for nullability and Java interop bugs."
- Trigger: "Should this Kotlin API expose a Flow or a suspend function?"
- Near miss: "Implement this Java service." Expected: no Kotlin skill.

## compiler-engineering
- Trigger: "Build a lexer, precedence parser, typed AST, CFG, and LLVM IR lowering."
- Trigger: "Debug name resolution and malformed phi nodes in our compiler."
- Trigger: "Review this ANTLR4 grammar, lexer modes, error recovery, and visitor-to-AST lowering."
- Near miss: "Configure the Kotlin compiler options." Expected: `kotlin-best-practices`.

## refactoring
- Trigger: "Extract these three duplicated blocks into one method without changing behavior."
- Trigger: "Clean up the structure of this module - no behavior change."
- Trigger: "There are no tests here; get it safe to restructure."
- Near miss: "This function returns the wrong value - fix it." Expected: `code-review` or `spec-workflow`, not `refactoring`.

## software-craft (hub)
- Trigger: "Is this dependency direction right across the whole codebase?"
- Trigger: "Apply SOLID and clean up the error-handling strategy across modules."
- Trigger: "What testing discipline and coding principles should this module follow?"
- Near miss: "Should this Kotlin API expose a Flow?" Expected: `kotlin-best-practices`, not the hub alone.

## Outside discovery

These are explicit-load tools, not routing targets:

- `document-intelligence`: "Extract the pin table from this scanned datasheet" ->
  read `agents-workflow/optional/document-intelligence/SKILL.md`.
- `skill-forge`: "Create a reusable firmware skill" -> read
  `agents-workflow/maintenance/skill-forge/SKILL.md`.
- `knowledge-graph`: "Find what is adjacent to this spec" -> run
  `agents-workflow/maintenance/knowledge-graph/scripts/graph_query.py`.

Near miss for the optional set: "Summarize this Markdown file" -> read it
directly; no optional skill.

## Shadowing checks (exactly one skill should win)

- "Commit these changes" -> `git-workflow` only (not `issue-workflow`).
- "Audit this module deeply" -> `code-review` (deep-audit mode), nothing else.
- "Write a spec for this feature" -> `spec-workflow` only.
- "Find what we decided about the USB clock last month" -> `agent-memory`, not
  `deep-research`.
- "Record what we decided and why, permanently" -> `agent-memory` or a spec/ADR,
  not `deep-research`.
- "Restructure without changing behavior" -> `refactoring` only.
- "Extract the table from this PDF" -> explicit optional `document-intelligence`,
  not `deep-research`.

## Agent discovery
- `python3 agents-workflow/maintenance/skill-forge/scripts/skill_forge.py agents status`
  reports every surface linked on every machine where a routing run is recorded.
- A skill that never triggers on one host and always triggers on another is
  usually a missing surface, not a description bug.
