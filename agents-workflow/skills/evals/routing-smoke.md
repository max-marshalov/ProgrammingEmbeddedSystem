# Skill Routing Smoke Tests

Manual checklist: run each prompt in a fresh context (or judge from frontmatter
descriptions alone) and verify the expected skill is selected. Re-run after any
change to skill names or descriptions.

Every authored skill owes **three triggers and one near-miss** here before its
body is written (`skills/AUTHORING.md`). Routing is model-dependent: record which
host and model a run used, or the result means nothing (`skills/AGENT-COMPAT.md`).

## agent-memory
- Trigger: "Start a repo task and record persistent session notes."
- Trigger: "Resume the latest work from memory and update the session summary."
- Near miss: "Explain what memory means in C programming." Expected: no `agent-memory` unless repo task state is involved.

## brainstorming
- Trigger: "Give me several implementation approaches and tradeoffs before coding."
- Near miss: "Make the obvious typo fix." Expected: no `brainstorming`.

## deep-research
- Trigger: "Research current evidence and recommend the best approach."
- Trigger: "Investigate this STM32/USB behavior using local files and external docs."
- Near miss: "Rename this local variable." Expected: no `deep-research`.

## git-workflow
- Trigger: "Review the current git changes, commit them, and push."
- Trigger: "Create a GitHub PR for this branch."
- Trigger: "Help me resolve these rebase conflicts."
- Trigger: "Triage the open issues and label them."
- Near miss: "Explain what git is conceptually." Expected: usually no repo workflow.

## spec-workflow
- Trigger: "Implement a non-trivial feature; write the spec first."
- Trigger: "Review this design doc for implementation readiness."
- Trigger: "I changed two files under specs/ - update the index."
- Near miss: "Fix one spelling mistake." Expected: stub only or no full spec.

## code-review
- Trigger: "Review this PR for correctness and risk."
- Trigger: "Do a deep audit of the payments module - we suspect a concurrency bug."
- Near miss: "Format this file." Expected: no `code-review`.

## issue-workflow
- Trigger: "Capture: create a task for adding CSV export with a DoD."
- Trigger: "Issue #42 is in status:todo - execute it."
- Trigger: "Report - show project status."
- Near miss: "Commit these changes." Expected: `git-workflow`, no `issue-workflow`.

## skill-forge
- Trigger: "Implement this in Go." (no go-best-practices skill exists) Expected: `skill-forge` then the new skill.
- Near miss: "Review this PR." Expected: `code-review`, no `skill-forge`.

## prompt-archive
- Trigger: Every user message in a repository task. Expected: archive before other work.
- Trigger: "Continue yesterday's task." Expected: append to today's dated prompt file and update `prompts/ROUTER.md`.
- Near miss: Tool output or an assistant response. Expected: never archive it.

## kotlin-best-practices
- Trigger: "Implement this Kotlin service with coroutines and a stable public API."
- Trigger: "Review this Kotlin/JVM module for nullability and Java interop bugs."
- Near miss: "Implement this Java service." Expected: no Kotlin skill.

## compiler-engineering
- Trigger: "Build a lexer, precedence parser, typed AST, CFG, and LLVM IR lowering."
- Trigger: "Debug name resolution and malformed phi nodes in our compiler."
- Trigger: "Review this ANTLR4 grammar, lexer modes, error recovery, and visitor-to-AST lowering."
- Trigger: "Find ambiguity and SLL/LL performance problems in these `.g4` rules."
- Near miss: "Configure the Kotlin compiler options." Expected: `kotlin-best-practices`.

## graphviz-tools
- Trigger: "Render this DOT dependency graph to accessible SVG."
- Trigger: "Choose a Graphviz layout engine and reduce edge crossings."
- Near miss: "Find related nodes in project memory." Expected: `knowledge-graph`.

## adr-audit
- Trigger: "Why is this system split into client and server? Write it down as decision records."
- Trigger: "Produce ADRs for the architectural decisions already in this codebase."
- Trigger: "We are about to replace the transport - record the original decision first."
- Near miss: "Write a spec for the new export feature." Expected: `spec-workflow` (planned change, not a recorded decision).

## refactoring
- Trigger: "Extract these three duplicated blocks into one method without changing behavior."
- Trigger: "Clean up the structure of this module - no behavior change."
- Trigger: "There are no tests here; get it safe to restructure."
- Near miss: "This function returns the wrong value - fix it." Expected: `code-review` / `spec-workflow`, not `refactoring` (that is a behavior change).

## context-management
- Trigger: "This topic spans several sessions - record the decisions and findings so far."
- Trigger: "Pause here and leave a clean handoff for the next session on this feature."
- Trigger: "What did we decide about the message framing on this topic?"
- Near miss: "Note where I stopped in this task." Expected: `agent-memory` (session state, not topic knowledge).

## brainstorming
- Trigger: "Give me several implementation approaches and tradeoffs before coding."
- Trigger: "There are multiple plausible designs here - compare them."
- Trigger: "What is the most conservative option and what is the most aggressive one?"
- Near miss: "Make the obvious typo fix." Expected: no `brainstorming`.

## document-intelligence
- Trigger: "Pull the pin assignment table out of this datasheet PDF."
- Trigger: "Extract the values from this spreadsheet and turn them into a config."
- Trigger: "This scan has no text layer - get the content out of it."
- Near miss: "Summarize this Markdown file in the repo." Expected: read it directly, no extraction skill.

## skill-forge
- Trigger: "Implement this in Go." (no go-best-practices skill exists) Expected: `skill-forge` then the new skill.
- Trigger: "We need a reusable skill for our firmware conventions."
- Trigger: "Claude cannot see any of these skills - fix discovery." Expected: `skill-forge` (`agents link`).
- Near miss: "Review this PR." Expected: `code-review`, no `skill-forge`.

## software-craft / hub-vs-branch
- Trigger: "Is this dependency direction right across the whole codebase?" Expected: `software-craft`.
- Near miss: "Should this Kotlin API expose a Flow or a suspend function?" Expected: `kotlin-best-practices`.

## deep-research vs hyperresearch
- Trigger: "What baud rate does this device use? Check the datasheet." Expected: `deep-research`.
- Trigger: "The sources disagree about this and I need an audited report with provenance." Expected: `hyperresearch`.
- Near miss: "What did we find out about this last week?" Expected: `agent-memory` / `knowledge-graph` retrieval, not a new research run.

## Vendor set: emilkowalski-skills (web motion)
- Trigger: "This dropdown animation feels wrong - fix the easing and duration." Expected: `emil-design-eng`.
- Trigger: "Name the effect where the sheet rubber-bands at the end." Expected: `animation-vocabulary`.
- Near miss: "Is this form accessible?" Expected: `ui-design` (hub), not a motion skill.
- Near miss: "Animate this Qt desktop view." Expected: `ui-design` + a toolkit skill; the vendor set is web-only.

## Agent discovery (not a routing test)
- `skill_forge.py agents status` reports every surface linked, on every machine
  where a routing run is recorded. A skill that never triggers on one host and
  always triggers on another is usually a missing surface, not a description bug.

## Shadowing checks (exactly one skill should win)
- "Commit these changes" -> `git-workflow` only (not `issue-workflow`).
- "Audit this module deeply" -> `code-review` (deep-audit mode), nothing else.
- "Write a spec for this feature" -> `spec-workflow` only.
- "Find what we decided about the USB clock last month" -> `knowledge-graph` or `agent-memory` retrieval, not `deep-research`.
- "Record what we decided and why, permanently" -> `adr-audit` (decision) or `context-management` (topic state), not `agent-memory`.
- "Restructure without changing behavior" -> `refactoring` only (not `code-review`).
- "Extract the table from this PDF" -> `document-intelligence` only (not `deep-research`).

## project-workflow
- Trigger: "Onboard to this codebase - map the entry points and modules."
- Trigger: "Document the behavior of the login flow as contracts."
- Trigger: "Describe the settings screen: states, actions, navigation."
- Trigger: "Update the task registry and document registry."
- Trigger: "Write a task brief for another agent to implement export (indexable, with DoD and acceptance criteria)."
- Near miss: "Issue #42 is in status:todo - execute it." Expected: `git-workflow`, not `project-workflow`.

## ui-design (UX/UI hub)
- Trigger: "Design and review the settings screen for usability and accessibility."
- Trigger: "Check this form for error handling and validation UX."
- Trigger: "Run a heuristic evaluation of the dashboard."
- Trigger: "Make this screen accessible: keyboard, contrast, screen reader."
- Near miss: "Fix the JavaFX Application Thread freeze." Expected: `deep-research` for toolkit APIs, not `ui-design`.
- Branch rule: UI code = `ui-design` (decide UX) + toolkit skill (implement) + `project-workflow` (record contracts/screens).

## software-craft (code-craft hub)
- Trigger: "Apply SOLID and clean up the error-handling strategy across modules."
- Trigger: "What testing discipline and coding principles should this module follow?"
- Near miss: "Python implementation of the parser." Expected: `software-craft` + `deep-research`; `skill-forge` if a reusable specialization is needed.
- Near miss: "Review this PR." Expected: `code-review` (quality branch).
- Branch rule: hub decides the principle; branch states the language/tool mechanism.

## Firmware without a domain skill
- "Assess real-time firmware timing and ISR safety." -> `deep-research` for hardware evidence.
- "STM32 clock tree and DMA setup." -> `deep-research`; do not select an absent skill.
- "Create a reusable firmware skill." -> `skill-forge`.
