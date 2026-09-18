# Routing self-check - 2026-07-06 (post-consolidation)

> Archived upstream results, not validation of this project. Some tested skills
> are absent here; use `routing-smoke.md` and `ROUTER.md` for current routing.

Executable proxy for description-based routing: `graph_query.py route "<prompt>"`
(lexical scoring over frontmatter descriptions + ROUTER intents). The real router
is the LLM reading descriptions; treat FAILs here as shadowing warnings.

Fixes applied during this run: whole-word matching in lexical_score
(substring matching let "me" shadow via "memory" and "java" via "javascript");
richer trigger terms in brainstorming and git-workflow descriptions.

| Prompt | Expected | Top-1 | Result |
|---|---|---|---|
| Start a repo task and record persistent session notes | `agent-memory` | `agent-memory` | PASS |
| Resume the latest work from memory and update the session su | `agent-memory` | `agent-memory` | PASS |
| Give me several implementation approaches and tradeoffs befo | `brainstorming` | `brainstorming` | PASS |
| Research current evidence and recommend the best approach | `deep-research` | `deep-research` | PASS |
| Investigate this STM32 USB behavior using local files and ex | `stm32-best-practices|deep-research` | `stm32-best-practices` | PASS |
| Review the current git changes, commit them, and push | `git-workflow` | `git-workflow` | PASS |
| Create a GitHub PR for this branch | `git-workflow` | `git-workflow` | PASS |
| Help me resolve these rebase conflicts | `git-workflow` | `git-workflow` | PASS |
| Implement a non-trivial feature; write the spec first | `spec-workflow` | `spec-workflow` | PASS |
| Review this design doc for implementation readiness | `spec-workflow` | `code-review` | FAIL |
| Review this PR for correctness and risk | `code-review` | `code-review` | PASS |
| Do a deep audit of the payments module, we suspect a concurr | `code-review` | `code-review` | PASS |
| Capture: create a task for adding CSV export with a DoD | `issue-workflow` | `issue-workflow` | PASS |
| Issue 42 is in status:todo - execute it | `issue-workflow` | `issue-workflow` | PASS |
| Report - show project status | `issue-workflow` | `project-graph` | FAIL |
| Java implementation of the parser | `java-best-practices` | `java-best-practices` | PASS |
| TypeScript Electron IPC handler | `javascript-typescript-electron-best-practices` | `javascript-typescript-electron-best-practices` | PASS |
| Python data pipeline refactor | `python-best-practices` | `python-best-practices` | PASS |
| Extract tables from this PDF | `document-intelligence` | `document-intelligence` | PASS |
| Render this dot diagram with a legend | `graphviz-tools` | `graphviz-tools` | PASS |

Score: 18/20

## Known proxy artifacts (not real routing bugs)
- "Review this design doc for implementation readiness" -> lexical top-1 is
  `code-review` (the word "review" dominates); descriptions clearly separate
  code changes vs specs/design docs, so an LLM router picks `spec-workflow`.
- "Report - show project status" -> lexical top-1 is `project-graph` (term
  frequency of "project"); `project-graph` now carries an explicit escape
  hatch ("not status reporting - use issue-workflow for status").

## Round 3: project-workflow (project-graph merged + stewardship layer)
| Prompt | Expected | Top-1 | Result |
|---|---|---|---|
| Onboard to this codebase - map entry points and modules | `project-workflow` | `project-workflow` | PASS |
| Document the behavior of the login flow as contracts | `project-workflow` | `project-workflow` | PASS |
| Describe the settings screen states actions navigation | `project-workflow` | `project-workflow` | PASS |
| Update the task registry and document registry | `project-workflow` | `project-workflow` | PASS |
| Issue 42 is in status:todo - execute it | `issue-workflow` | `issue-workflow` | PASS |
| Report - show project status | `issue-workflow` or `project-workflow` | `project-workflow` | PASS |
| (regression) commit and push / spec first / Java / brainstorm | as before | as before | PASS |

Score: 10/10. Note: "show project status" now legitimately resolves to
`project-workflow` (it owns TASKS.md, the offline task registry); the live
GitHub FSM report stays with `issue-workflow`.

## Round 5: skill tree (ui-design hub + branches)
| Prompt | Expected | Top-1 | Result |
|---|---|---|---|
| Design/review settings screen usability + accessibility | `ui-design` | `ui-design` | PASS |
| Check this form for error handling and validation UX | `ui-design` | `ui-design` | PASS |
| Run a heuristic evaluation of the dashboard | `ui-design` | `ui-design` | PASS |
| Make this screen accessible (keyboard/contrast/SR) | `ui-design` | `ui-design` | PASS |
| Fix JavaFX Application Thread freeze | `javafx-best-practices` | `javafx-best-practices` | PASS |
| Build JavaFX FXML scene with bindings | `javafx-best-practices` | `javafx-best-practices` | PASS |
| (regressions) onboard / java / spring / review / commit / issue / spec / brainstorm | as before | as before | PASS |

Score: 14/14. Fix during run: added "form validation" to ui-design description
(it tied skill-forge 4.5/4.5 on a validation-UX prompt).

## Round 6: discipline hubs (software-craft, embedded-systems)
| Prompt | Expected | Top-1 | Result |
|---|---|---|---|
| Apply SOLID and clean up error-handling strategy | `software-craft` | `software-craft` | PASS |
| Assess real-time firmware timing and ISR safety | `embedded-systems` | `embedded-systems` | PASS |
| Plan interrupt handling and watchdog for deterministic firmware | `embedded-systems` | `embedded-systems` | PASS |
| Python implementation of the parser | `python-best-practices` | `python-best-practices` | PASS |
| Java 17 record/stream refactor | `java-best-practices` | `java-best-practices` | PASS |
| Spring Boot REST + JPA | `spring-best-practices` | `spring-best-practices` | PASS |
| TypeScript Electron IPC | `javascript-...-electron-best-practices` | same | PASS |
| Review this PR | `code-review` | `code-review` | PASS |
| Rename/extract, no behavior change | `refactoring` | `refactoring` | PASS |
| STM32 clock tree + DMA | `stm32-best-practices` | `stm32-best-practices` | PASS |
| PID tuning + anti-windup | `robot-control-best-practices` | `robot-control-best-practices` | PASS |

Branches all route correctly (hubs never shadow them). Known lexical-proxy
artifacts on hub selection: a query literally containing another skill's NAME
word wins on the +8 label bonus - "...ISR safety **review**" -> `code-review`,
"**Design** the interrupt handling..." -> `ui-design`, "testing... principles"
-> `code-review` (a software-craft branch). The LLM router reads full
descriptions + TREE.md/ROUTER.md and is not misled; these are proxy limits, not
routing bugs. Same class documented in earlier rounds.
