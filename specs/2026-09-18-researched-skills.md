# R-SKILLS-2: Add researched project skills

## Problem

The project needs an always-on user-prompt archive, Kotlin implementation
guidance, compiler engineering guidance, and a researched Graphviz workflow.
The current router does not expose Graphviz and has no Kotlin/compiler branches.

## Approach

- Add `prompt-archive` as a baseline process skill with a deterministic append
  helper and a daily Markdown index under project-root `prompts/`.
- Add `kotlin-best-practices` and `compiler-engineering` under `software-craft`,
  with primary-source reference cards and focused supporting references.
- Revise `graphviz-tools` from official Graphviz documentation, test its scripts,
  and register it without overlapping `knowledge-graph`.
- Register the user-added `issue-workflow` across delivery lists, FSM ownership,
  routing, graph relationships, project-workflow boundaries, and smoke cases.
- Extend `compiler-engineering` with an official-source ANTLR4 playbook covering
  grammar structure, lexer modes, AST lowering, recovery, prediction, and testing.
- Update AGENTS, ROUTER, TREE, graph edges, and routing smoke cases together.

## Constraints

- Prompt bodies must remain verbatim. Archive only user messages, never system,
  developer, assistant, or tool content.
- Skills remain agent-neutral, progressively disclosed, and independently useful.
- No new runtime dependency is introduced.

## Verification

- Validate each authored skill with both repository and system validators.
- Run prompt-archive helper tests across same-day and next-day cases.
- Compile and exercise Graphviz scripts against valid and invalid DOT.
- Build the knowledge graph and check routing triggers for all four skills.

## Acceptance criteria

- Every active router target resolves to a present `SKILL.md`.
- The baseline is required by AGENTS and maintains `prompts/ROUTER.md`.
- Kotlin and compiler skills contain at least five T1/T2 source cards each.
- ANTLR4 requests route directly to `compiler-engineering` and its reference gives
  actionable build, grammar, diagnostic, performance, and test guidance.
- Graphviz is routed separately from knowledge-graph and its scripts pass smoke tests.
- Capture/execute/report routes to `issue-workflow`; ordinary Git operations stay
  with `git-workflow`.
