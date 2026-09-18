# Coverage report

| Atomic item | Status | Independent primary sources |
|---|---:|---|
| Generator/runtime contract | Well-covered | ANTLR repository/versioning, releases, Gradle plugin |
| Grammar structure and entry rules | Well-covered | grammar docs, parser-rule docs, tool options |
| Lexer priority, modes, channels | Well-covered | lexer-rule docs, wildcard docs, grammar docs |
| Parse tree to AST | Adequate | listener docs, parser runtime API, grammars-v4 convention |
| Diagnostics and recovery | Well-covered | DefaultErrorStrategy, BailErrorStrategy, DiagnosticErrorListener |
| ALL(*), SLL/LL, ambiguity | Well-covered | ALL(*) report, PredictionMode API, ParserATNSimulator API |
| Performance | Adequate | ALL(*) report, PredictionMode/DecisionInfo APIs |
| CI and tests | Adequate | Gradle plugin, tool options, grammars-v4 corpus |

No atomic item remained uncovered after the targeted second search wave.
