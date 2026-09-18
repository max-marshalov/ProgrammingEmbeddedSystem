# Summary

- Added mandatory `prompt-archive`; three user messages are preserved verbatim in
  the dated file and indexed by `prompts/ROUTER.md`.
- Added researched `kotlin-best-practices` and `compiler-engineering` skills with
  primary-source cards and progressively disclosed references.
- Expanded `graphviz-tools`, output formats, and template CLI; its DOT/SVG/JSON/
  compose smoke tests pass with Graphviz 14.1.2.
- Registered user-added `issue-workflow` across AGENTS, ROUTER, TREE, project
  workflow boundaries, graph edges, and routing evals.
- Fixed grouped ROUTER intent parsing and made `prompt-archive` visible as the
  routing baseline.
- All router targets exist (46 skills); five system skill validations, three
  repository quality validations, Python compilation, graph build, and diff
  whitespace checks pass. Spec: R-SKILLS-2.
- Extended `compiler-engineering` with an official-source ANTLR4 playbook covering
  version pinning, grammar/lexer design, visitors and AST lowering, recovery,
  ALL(*) prediction, ambiguity diagnostics, performance, and test strategy.
- Installed Hyperresearch CLI 0.9.0 from the pinned vendor commit with uv-managed
  Python 3.13.15; both `hyperresearch` and `hpr` entrypoints pass smoke checks.
