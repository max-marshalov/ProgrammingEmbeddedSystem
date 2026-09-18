# ANTLR4 compiler-skill research synthesis

## Generator and runtime contract

ANTLR releases the tool and target runtimes as a coordinated set and only promises
backward compatibility across patch updates. The skill should require an explicit,
aligned version pair, regeneration on minor upgrades, and generated sources that
are treated as build output rather than hand-maintained code.

## Grammar and lexer design

Whole-input rules need `EOF`. Lexer rules use longest-match selection with rule
order as the tie-breaker; modes are available only in lexer grammars. Channels
preserve trivia while `skip` discards it. Direct left recursion is supported, but
precedence and associativity still need focused tests. Actions and predicates bind
the grammar to a target runtime, so compiler semantics should normally live in a
visitor/listener and a separate AST builder.

## Parse tree, AST, and diagnostics

ANTLR's **parse tree** is a recognition tree. A compiler should lower it promptly into
owned AST nodes with stable source spans and explicit recovery placeholders. Both
lexer and parser need structured error listeners. Default recovery suits workflows
that want multiple diagnostics; bail recovery suits fail-fast probes and the first
stage of a carefully implemented two-stage parse.

## Prediction, performance, and testing

ANTLR4 uses adaptive prediction with SLL-style work and full-context LL fallback.
Exact ambiguity mode and the diagnostic listener belong in grammar tests because
they add cost. Production prediction changes require corpus benchmarks and correct
parser/token-stream reset semantics. Tests should cover tokens, channels, modes,
EOF, precedence, positive and negative corpora, recovery spans, fuzz termination,
and measured hot decisions.

## Sources

See `agents-workflow/skills/compiler-engineering/references/antlr4-best-practices.md`
for the primary-source list and the actionable engineering playbook derived from it.
