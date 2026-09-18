---
name: compiler-engineering
description: Designs, implements, tests, and reviews compilers, interpreters, transpilers, DSL frontends, and static-analysis pipelines, including ANTLR4 grammars and runtimes. Use for lexing, parsing, grammar ambiguity and recovery, parse-tree-to-AST lowering, name/type analysis, AST/HIR/IR, CFG, SSA, dataflow, optimization passes, code generation, diagnostics, and compiler testing; not for merely configuring an existing compiler.
license: Apache-2.0
metadata:
  kind: technology
  hub: software-craft
---

# Compiler Engineering

Domain branch of `software-craft`: use it for implementation quality, then apply
this skill to phase contracts, language semantics, IR invariants, and diagnostics.

## Default Approach

1. Write down the language/IR contract and current pipeline before changing code:
   source → tokens → syntax → semantic model → IR/CFG → transforms → target.
2. Preserve source locations and explicit invariants at every phase boundary.
   Reject malformed state close to where it is created.
3. Build the smallest correct phase, dump its output, verify it, and test it in
   isolation before adding recovery, optimization, or target complexity.

## Language Frontend Architecture

- Keep source management, lexer, parser, semantic analysis, IR, passes, and
  backend as separable modules with inspectable inputs and outputs.
- Define a source span as half-open byte/character offsets plus file identity;
  derive line/column lazily and preserve macro/include origin when applicable.
- Tokens carry kind, exact span, and literal payload. Trivia is either retained
  deliberately for formatting tooling or discarded by a documented boundary.
- The AST models language meaning, not parser mechanics: no precedence artifacts,
  punctuation nodes, or long-lived lexer tokens unless tooling requires a CST.
- Use arenas/IDs or owned nodes consistently. Do not mix implicit ownership,
  pointer identity, and structural identity.

## Lexical And Syntax Analysis

- Specify token precedence for ambiguous prefixes, Unicode policy, escapes,
  numeric overflow, comments, and EOF. A lexer must always consume input or emit
  EOF/error; zero-progress loops are bugs.
- Choose recursive descent/Pratt for hand-written expression grammars; use a
  generator when grammar scale, ambiguity analysis, or multi-target output earns it.
- Make associativity and precedence data explicit and test every boundary pair.
- Eliminate accidental ambiguity rather than hiding it with broad backtracking.
  Bound lookahead and memoization; malformed input must not become quadratic.
- Recovery synchronizes at grammar-aware boundaries and creates explicit error
  nodes. Limit cascades while preserving later independent diagnostics.
- Read [references/frontend-and-diagnostics.md](references/frontend-and-diagnostics.md)
  for CST vs AST, recovery, source maps, and diagnostic structure.
- For `.g4` grammars, generated recognizers, listeners/visitors, prediction modes,
  or ANTLR runtime integration, read
  [references/antlr4-best-practices.md](references/antlr4-best-practices.md).

## Semantic Analysis

- Separate name collection from resolution when forward references or recursion
  require it. Model lexical scopes and imports explicitly.
- Distinguish declaration identity, source spelling, and symbol-table key.
  Diagnose duplicate, missing, ambiguous, and inaccessible names separately.
- Define type representation, equality, subtyping/coercion, inference variables,
  and error/unknown types before implementing inference.
- Use an error type to continue analysis without pretending invalid expressions
  are valid; suppress diagnostics caused only by a prior error.
- Make overload resolution deterministic and report candidate rejection reasons.
- Constant evaluation must share language semantics for overflow, shifts, casts,
  short-circuiting, and undefined/trapping behavior.

## AST, IR, CFG, And SSA

- Introduce each representation only when it simplifies downstream work. Document
  what syntax/semantics it preserves and what has already been desugared.
- Every basic block has one entry, explicit successors/predecessors, and a valid
  terminator. Recompute or invalidate CFG analyses after structural changes.
- State IR invariants mechanically: operand/result types, dominance, ownership,
  side effects, terminators, block arguments/phi inputs, and symbol references.
- In SSA, each value has one definition; every use is dominated by its definition;
  phi/block arguments correspond exactly to predecessor edges and compatible types.
- Attach source locations through lowering. Generated instructions should map to
  the construct that best explains a diagnostic or debugger stop.
- Run a verifier after construction and after each mutating pass in debug/tests.
  See [references/ir-cfg-and-passes.md](references/ir-cfg-and-passes.md).

## Passes, Optimization, And Code Generation

- A pass declares required analyses, preserved analyses, mutation scope, and
  pre/post invariants. Invalidate cached facts conservatively.
- Keep canonicalization convergent, semantics-preserving, and cheap. Correctness
  must not depend on an optional canonicalization or optimization pass.
- Prove transformations against language semantics: overflow, aliasing, effects,
  exceptions, evaluation order, concurrency, and target data layout.
- Separate target-independent lowering from ABI/instruction selection. Make calling
  convention, layout, alignment, endianness, and relocation assumptions explicit.
- Verify target IR/object output with the target toolchain; do not compare only
  pretty-printed text when structural or executable validation is available.

## Diagnostics And Failure Handling

- Diagnostics carry stable ID/category, severity, primary span, message arguments,
  related spans/notes, and optional machine-applicable fixes.
- Describe the violated rule and the actionable correction. Point at the smallest
  useful span; show declaration/use relationships with notes.
- User program errors are data, not compiler exceptions. Reserve crashes/asserts
  for broken internal invariants and include the failing phase/IR dump.
- Bound resource use for hostile input: nesting, token/AST counts, recursion,
  constant folding, macro expansion, and diagnostic volume.

## Environments And Toolchain

- Pin the grammar generator, LLVM/MLIR, runtime, target triple, and data layout to
  project configuration. Documentation and APIs must match the pinned release.
- Provide deterministic phase dumps (`tokens`, `ast`, `typed`, `ir`, `cfg`) and a
  way to run/verify one pass. Stable dumps are debugging interfaces.
- Keep optimization levels reproducible; separate debug assertions/verifiers from
  release performance measurements.

## Testing Expectations

- Lexer: golden token/span tests plus fuzz/property checks for progress and EOF.
- Parser: precedence/associativity, valid corpus, recovery, and malformed-input
  termination. Round-trip tests apply only where syntax preservation is intended.
- Semantics: positive/negative scope and type cases; assert diagnostic IDs and
  spans, not only prose.
- IR/passes: verifier tests, before/after fixtures, idempotence where promised,
  differential/metamorphic tests, and randomized well-formed IR when useful.
- End-to-end: execute representative programs at multiple optimization levels and
  compare observable behavior; add target-specific tests only under that target.
- Every fixed crash gets a minimized regression input. See
  [references/testing-strategy.md](references/testing-strategy.md).

## Review Checklist

- Phase boundaries, ownership, source spans, and recovery progress are explicit.
- Grammar precedence/ambiguity and semantic scope/type rules have focused tests.
- AST/IR/CFG/SSA invariants are documented and mechanically verified.
- Pass analysis invalidation and semantic preservation are justified.
- Diagnostics are localized, stable, non-cascading, and actionable.
- Malformed/adversarial input terminates within bounded resources.
- Target/ABI assumptions and version pins are visible; regression fixtures pass.

## References

- Evidence and source cards: [references/official-compiler-engineering-guidance.md](references/official-compiler-engineering-guidance.md)
- Frontend and diagnostics: [references/frontend-and-diagnostics.md](references/frontend-and-diagnostics.md)
- IR, CFG, SSA, and passes: [references/ir-cfg-and-passes.md](references/ir-cfg-and-passes.md)
- Test matrix: [references/testing-strategy.md](references/testing-strategy.md)
- ANTLR4 engineering playbook: [references/antlr4-best-practices.md](references/antlr4-best-practices.md)
