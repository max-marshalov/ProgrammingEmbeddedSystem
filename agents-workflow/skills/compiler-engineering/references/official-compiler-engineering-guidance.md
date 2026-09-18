# Compiler engineering — primary source cards

Research date: 2026-09-18. LLVM/MLIR APIs evolve; use documentation shipped
with the version pinned by the target project.

## Sources

| # | Primary source | Trust | Used for |
|---|---|---|---|
| C1 | [LLVM language frontend tutorial](https://llvm.org/docs/tutorial/MyFirstLanguageFrontend/) | T1 | lexer, parser, AST, IR, control flow, JIT/AOT pipeline |
| C2 | [Clang internals manual](https://clang.llvm.org/docs/InternalsManual.html) | T1 | source locations, tokens, diagnostics, parser/Sema/AST boundaries |
| C3 | [LLVM Language Reference](https://llvm.org/docs/LangRef.html) | T1 | typed SSA, blocks, terminators, phi constraints |
| C4 | [LLVM analysis and transform passes](https://llvm.org/docs/Passes.html) | T1 | verifier, canonical CFG/loop forms, standard transformations |
| C5 | [LLVM testing infrastructure](https://llvm.org/docs/TestingGuide.html) | T1 | lit/FileCheck, regression organization, target constraints |
| C6 | [MLIR language reference](https://mlir.llvm.org/docs/LangRef/) | T1 | extensible typed IR, dialect and lowering boundaries |
| C7 | [MLIR operation canonicalization](https://mlir.llvm.org/docs/Canonicalization/) | T1 | convergence, semantics preservation, optional canonicalization |
| C8 | [ANTLR ALL(*) technical report](https://www.antlr.org/papers/allstar-techreport.pdf) | T2 upstream | ambiguity, left recursion, prediction, error recovery |
| C9 | [ANTLR grammar structure](https://github.com/antlr/antlr4/blob/master/doc/grammars.md) | T1 upstream | grammar kinds, imports, modes/channels constraints |
| C10 | [ANTLR lexer and wildcard rules](https://github.com/antlr/antlr4/blob/master/doc/lexer-rules.md) | T1 upstream | token priority, modes, channels, lexer commands |
| C11 | [ANTLR parser rules](https://github.com/antlr/antlr4/blob/master/doc/parser-rules.md) | T1 upstream | entry rules, labels, contexts, recovery hooks |
| C12 | [ANTLR runtime prediction modes](https://www.antlr.org/api/Java/org/antlr/v4/runtime/atn/PredictionMode.html) | T1 API | SLL, LL, and exact ambiguity diagnostics |
| C13 | [ANTLR default error strategy](https://www.antlr.org/api/Java/org/antlr/v4/runtime/DefaultErrorStrategy.html) | T1 API | recover-and-continue parsing |
| C14 | [ANTLR bail error strategy](https://www.antlr.org/api/Java/org/antlr/v4/runtime/BailErrorStrategy.html) | T1 API | fail-fast and two-stage parsing |
| C15 | [ANTLR versioning policy](https://github.com/antlr/antlr4) | T1 upstream | generator/runtime pinning and regeneration policy |
| C16 | [Gradle ANTLR plugin](https://docs.gradle.org/current/userguide/antlr_plugin.html) | T1 vendor | reproducible generation tasks and explicit tool dependency |

## Confirmed findings

- A practical frontend has explicit lexing, parsing/AST, IR generation, control
  flow, optimization, and target emission stages [C1].
- Clang keeps tokens between lexer/parser, semantic work in Sema, and generally
  immutable AST nodes; diagnostics retain structured IDs and source locations [C2].
- LLVM IR is typed SSA. Phi nodes are first in blocks and have one incoming pair
  per predecessor; malformed IR should be rejected by a verifier [C3, C4].
- Compiler regression tests should be small, deterministic, and constrained to
  the targets/features they actually require [C5].
- Multi-level IRs make representation boundaries explicit through dialects and
  conversions rather than one universal representation [C6].
- Canonicalization must converge and preserve semantics; pipelines cannot depend
  on optional canonicalization for correctness [C7].
- Parser recovery reduces cascades by resynchronizing after errors; ambiguous or
  recursive expression grammars need an explicit prediction strategy [C8].
- ANTLR lexer modes require a lexer grammar; parser and lexer rules have distinct
  naming and composition contracts [C9-C11].
- Exact ambiguity detection is a diagnostic mode with additional cost; default
  recovery and fail-fast parsing serve different product workflows [C12-C14].
- ANTLR minor releases can be breaking, so generator and runtime versions must be
  pinned together and recognizers regenerated on upgrade [C15].
- Gradle builds must declare the ANTLR4 tool dependency explicitly and should run
  generation as part of compilation rather than relying on hand-generated files [C16].
