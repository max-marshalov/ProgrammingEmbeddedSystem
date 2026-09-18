# ANTLR4 engineering playbook

Use this reference for ANTLR4 grammar design, generated-runtime integration,
parse-tree lowering, diagnostics, ambiguity analysis, performance, and testing.
The grammar is a language interface: review and test it like source code.

## 1. Pin the generator/runtime contract

- Pin the ANTLR tool and target runtime explicitly. Keep their release lines
  aligned and regenerate every recognizer on an ANTLR minor-version upgrade.
  ANTLR does not promise ordinary SemVer compatibility across minor releases.
- Generate code in the build directory from committed `.g4` inputs. Never edit
  generated files. CI should regenerate or compile them so stale output fails.
- Treat tool options, target language, encoding, package, imported grammars, and
  token vocabulary as build inputs. Make generation deterministic and inspectable.
- For Gradle, declare `antlr("org.antlr:antlr4:<version>")`; otherwise its ANTLR
  plugin can fall back to ANTLR 2. Add the matching target runtime separately.
  Prefer task arguments such as `-visitor` and `-long-messages` over code injected
  through grammar headers.

## 2. Shape the grammar around stable language concepts

- Put `EOF` in every whole-file or whole-fragment entry rule. Without it, a
  successful prefix parse can silently leave invalid trailing input unread.
- Use lowercase parser rules and uppercase lexer rules. Give rules semantic names
  and keep stable public entry rules small; callers depend on their context types.
- Label outer alternatives when downstream code needs distinct node kinds. Label
  all alternatives in that rule or none, and use element/list labels to avoid
  brittle positional child access.
- ANTLR4 supports direct left recursion and rewrites it for precedence parsing.
  Keep precedence and associativity in one obvious expression rule or explicit
  precedence ladder; test every operator pair and associativity boundary. Remove
  indirect/mutual left recursion instead of attempting to hide it.
- Prefer a separate lexer grammar plus parser grammar with `tokenVocab` when using
  lexer modes, multiple parsers, or target-agnostic reuse. A combined grammar is
  adequate for a small, single-target language without modes.
- Keep application semantics out of `.g4`. Prefer visitors/listeners and a
  separate AST builder. Embedded actions and semantic predicates are written in
  the target language, reduce portability, and couple recognition to mutable code.
- Use semantic predicates only for context that syntax cannot express cleanly.
  Make them fast, deterministic, side-effect-free, and independent of speculative
  execution count; test every gated alternative directly.

## 3. Design lexers deliberately

- Remember the selection rule: the lexer prefers the rule consuming the most
  characters; ties go to the earlier rule. Put specific same-length tokens before
  general rules such as `IDENTIFIER`, then test every keyword/operator prefix.
- Use `fragment` rules for reusable character classes. Define the Unicode,
  newline, escape, normalization, and malformed-literal policy explicitly.
- Send comments/whitespace to a named or `HIDDEN` channel when formatting,
  documentation, or exact-source tooling needs them. Use `skip` only when their
  loss is an intentional phase boundary.
- Use modes for genuinely different lexical contexts such as strings, templates,
  or embedded languages. Modes require a lexer grammar. Pair every `pushMode` with
  a reachable `popMode`, decide what EOF means in each mode, and test unterminated
  constructs plus nested transitions.
- Use `more` only when one logical token spans mode transitions; verify final token
  type, text, channel, start/stop offsets, and behavior at EOF.
- Prefer explicit negated sets and terminators to broad `.*?`. Nongreedy loops
  change later choice behavior to first-match wins and can make dead alternatives.
  Test delimiters, escaped delimiters, empty bodies, and missing closers.
- Attach an error listener to the lexer as well as the parser. Token-recognition
  errors happen before parser recovery and otherwise disappear from diagnostics.

## 4. Keep parsing separate from the compiler AST

- Treat ANTLR's parse tree as a concrete recognition tree, not the compiler AST.
  Lower it promptly into owned domain nodes with explicit source spans, invariants,
  and error nodes. Do not retain parser contexts in semantic or IR layers.
- Use a visitor when each subtree synthesizes a value such as an AST node. Every
  override must explicitly visit required children. Use a listener when independent
  enter/exit events or extraction are the natural model.
- Keep source text/token access inside the frontend adapter. Pass stable spans and
  decoded literal values downstream rather than runtime-specific token objects.
- Recovered contexts can contain inserted tokens, error nodes, absent children, or
  partial alternatives. Validate before AST construction and never use `!!`/casts
  to pretend recovery produced a complete tree.
- Disable parse-tree construction only for a measured recognition-only path. AST
  visitors, post-parse listeners, IDE features, and tree diagnostics require it.

## 5. Own diagnostics and recovery

- Remove console error listeners and install structured listeners on lexer and
  parser. Capture phase, stable code/category, offending token, half-open span,
  expected tokens, rule stack, and underlying exception without printing in the
  library layer.
- `DefaultErrorStrategy` attempts local recovery and continued parsing; use it for
  editor or batch workflows that benefit from multiple errors. Bound cascades and
  translate runtime wording into language-level diagnostics at the adapter edge.
- `BailErrorStrategy` cancels on the first syntax error. Use it for fail-fast
  probes or a correctly implemented first SLL stage, not as the default for user
  diagnostics.
- Customize `ANTLRErrorStrategy` only when tests prove the default recovery violates
  a language boundary. A custom strategy must always consume, return, throw, or
  reach EOF and must preserve useful later diagnostics.
- Keep syntax failure separate from semantic failure. Do not run ordinary semantic
  analysis on malformed nodes unless the AST builder created explicit placeholders.

## 6. Diagnose ambiguity before tuning prediction

- Understand the default: ANTLR's adaptive ALL(*) machinery begins with an SLL-like
  simulation and can use full parser context for LL prediction. A full-context
  event is a diagnostic signal, not automatically a grammar bug.
- During grammar development, combine representative inputs with
  `DiagnosticErrorListener` and `LL_EXACT_AMBIG_DETECTION` to find true ambiguous
  decisions. Exact ambiguity detection is deliberately expensive; keep it out of
  the production hot path.
- Fix unintended ambiguity in the grammar. Do not silence it by reordering
  alternatives unless priority is part of the language definition and covered by
  tests. Record intentional ambiguity and the chosen alternative.
- Do not force global `SLL` merely because it benchmarks faster. SLL may reject
  valid inputs that require LL context. A two-stage SLL/LL path must use
  `BailErrorStrategy`, rewind the token stream, reset or recreate parser state,
  restore listeners/strategy, and rerun in LL; test invalid inputs in both stages.
- Profile with representative corpora before rewriting. Inspect decision metrics,
  maximum lookahead, LL fallback, ambiguities, context sensitivity, allocations,
  and parse-tree cost. Optimize a measured decision rather than the grammar broadly.

## 7. Test the recognizer as a language boundary

- Make ANTLR generation warnings and errors visible in CI. Review unreachable
  lexer rules, implicit tokens, and empty-token paths; detect parser ambiguity with
  diagnostic runs over the positive and negative corpus.
- Lexer tests assert token type, exact text, channel, span, mode transitions, EOF,
  Unicode, comments, escapes, and malformed input. Include every overlapping prefix.
- Parser-positive tests invoke the intended entry rule, require EOF, assert zero
  lexer/parser errors, and verify AST shape rather than only parse success.
- Parser-negative tests assert stable diagnostic code and span, bounded recovery,
  useful subsequent errors, and termination. Minimize every crash or hang input.
- Add an operator matrix for precedence and associativity, corpus tests for real
  programs, and boundary tests for nesting and long lists. Snapshot parse trees only
  for small grammar-focused cases; prefer semantic AST assertions for compiler tests.
- Fuzz tokens and malformed text with time/memory limits. Check that lexer and parser
  always progress, diagnostics are capped, and hostile nesting cannot exhaust the
  process. Benchmark cold and warmed runs separately.
- When supporting several ANTLR targets, run the same accepted/rejected corpus and
  AST fixtures against each runtime; target feature parity can lag.

## Review checklist

- Tool/runtime versions are pinned together; generated code is reproducible.
- Whole-input entry rules end in `EOF`; no valid-looking prefix parse remains.
- Lexer overlap, modes, channels, delimiters, Unicode, and EOF are tested.
- Direct left recursion/precedence is intentional; indirect recursion is absent.
- Grammar actions/predicates are absent or narrowly justified and tested.
- Parse tree is lowered into an owned AST with spans and explicit error nodes.
- Lexer and parser diagnostics are structured; recovery cannot stall or cascade.
- Ambiguity checks run in tests; production prediction changes are benchmarked.
- Positive, negative, fuzz, corpus, and performance suites cover the language edge.

## Primary sources

Research date: 2026-09-18. Follow the documentation for the pinned ANTLR release.

- [ANTLR4 repository and versioning policy](https://github.com/antlr/antlr4)
- [Grammar structure](https://github.com/antlr/antlr4/blob/master/doc/grammars.md)
- [Lexer rules and modes](https://github.com/antlr/antlr4/blob/master/doc/lexer-rules.md)
- [Wildcard and nongreedy behavior](https://github.com/antlr/antlr4/blob/master/doc/wildcard.md)
- [Parser rules and alternative labels](https://github.com/antlr/antlr4/blob/master/doc/parser-rules.md)
- [Direct left-recursion transformation](https://github.com/antlr/antlr4/blob/master/doc/left-recursion.md)
- [Semantic predicates](https://github.com/antlr/antlr4/blob/master/doc/predicates.md)
- [Parse-tree listeners](https://github.com/antlr/antlr4/blob/master/doc/listeners.md)
- [Tool options](https://github.com/antlr/antlr4/blob/master/doc/tool-options.md)
- [Target-agnostic grammar guidance](https://github.com/antlr/antlr4/blob/master/doc/target-agnostic-grammars.md)
- [Java runtime: prediction modes](https://www.antlr.org/api/Java/org/antlr/v4/runtime/atn/PredictionMode.html)
- [Java runtime: diagnostic listener](https://www.antlr.org/api/Java/org/antlr/v4/runtime/DiagnosticErrorListener.html)
- [Java runtime: default error strategy](https://www.antlr.org/api/Java/org/antlr/v4/runtime/DefaultErrorStrategy.html)
- [Java runtime: bail error strategy](https://www.antlr.org/api/Java/org/antlr/v4/runtime/BailErrorStrategy.html)
- [Adaptive LL(*) technical report](https://www.antlr.org/papers/allstar-techreport.pdf)
- [ANTLR grammars-v4 corpus](https://github.com/antlr/grammars-v4)
- [Gradle ANTLR plugin](https://docs.gradle.org/current/userguide/antlr_plugin.html)
