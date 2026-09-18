# Compiler test matrix

| Layer | Positive tests | Negative/invariant tests |
|---|---|---|
| Source manager | Unicode, CRLF, includes/origins | invalid UTF, offset boundaries |
| Lexer | token kinds, values, spans | unterminated literals/comments, progress fuzzing |
| Parser | precedence, associativity, nesting | recovery, EOF at each production, ambiguity |
| Semantics | scopes, types, overloads, constants | duplicate/ambiguous/missing names, cycles |
| AST/HIR | dump and visitor coverage | missing/error nodes, source-span integrity |
| CFG/SSA | branches, loops, merges | bad terminators, dominance, phi arity/type |
| Passes | before/after, idempotence | verifier after mutation, invalidation mistakes |
| Backend | ABI, layout, object/execution | unsupported target/features, relocation errors |
| End-to-end | examples at O0/O2 | differential behavior, minimized crash corpus |

## High-value techniques

- Golden outputs for stable tokens/AST/diagnostics; normalize only unstable fields.
- Differential tests between interpreter and compiled code, or O0 and optimized.
- Metamorphic tests: harmless parentheses/renaming/whitespace preserve semantics.
- Grammar and IR fuzzing with time/memory limits; minimize every discovered crash.
- Round-trip parse/print only when the printer promises syntax preservation.
- FileCheck-style structural assertions that match the required property without
  freezing unrelated instruction numbering or formatting.
