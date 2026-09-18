# Frontend and diagnostics

## Source model

- Keep immutable source buffers and compact spans/locations. Convert offsets to
  human line/column only for display.
- Preserve spelling and expansion/origin locations for macros or generated text.
- Assign every token a span, including synthetic/recovered tokens; mark synthetic
  origin explicitly so fixes do not edit imaginary text.

## CST, AST, and syntax APIs

- Use a CST/green tree when lossless formatting, IDE incrementality, or comments
  are product requirements. Use an AST when later phases need semantic structure.
- Do not overload one node model with incompatible lossless and semantic roles;
  provide a deliberate mapping when both are needed.
- Keep parser contexts out of long-lived semantic nodes unless the generator owns
  the public syntax-tree contract.

## Recovery

- On mismatch, report once at the earliest reliable location, then insert/delete
  a bounded token or synchronize to a construct boundary.
- Every recovery path must consume input, return, or reach EOF.
- Represent incomplete constructs explicitly so name/type analysis can continue
  without dereferencing missing children.

## Diagnostic structure

- Stable code and severity; message template with typed arguments.
- Primary span plus related notes/ranges and candidate explanations.
- Fix-its only when the edit is local, unambiguous, and validated against source.
- Cap cascades and sort deterministic output by file/span/code.
