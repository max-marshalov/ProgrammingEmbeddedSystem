---
name: software-craft
description: Language-independent code craft and design principles - SOLID, KISS, DRY, YAGNI, error-handling strategy, dependency and API boundaries, and testing discipline that every language inherits. Use for cross-language design or abstract code quality; use kotlin-best-practices for Kotlin and compiler-engineering for compiler pipelines.
license: Apache-2.0
metadata:
  kind: discipline
  hub: project-workflow
---

# Software Craft

The implementation-discipline hub: principles that hold in any language. Settle
the design/error/testing approach here, then branch to the language skill for
idiom-level specifics. For UI code use `ui-design`; for firmware/real-time use
`deep-research` for hardware-specific evidence.

Load a reference only when that area is in play:
- Design principles (SOLID, KISS/DRY/YAGNI, boundaries, dependencies): [references/principles.md](references/principles.md)
- Testing discipline (what to test, doubles, coverage of behavior): [references/testing.md](references/testing.md)
- Source cards: [references/sources.md](references/sources.md)

## Branches

Settle principles here, then apply the branch skill for language/task specifics:

| For | Branch skill |
|---|---|
| Kotlin language, APIs, coroutines, interop | `kotlin-best-practices` |
| Compiler frontend, semantics, IR/CFG/SSA, passes | `compiler-engineering` |
| Reviewing a diff / deep audit | `code-review` |
| Structural change without behavior change | `refactoring` |
| A language with no skill yet | `skill-forge` (add as a branch) |

## Default approach

1. Read the surrounding code first; follow the repo's existing structure,
   naming, and conventions before importing an outside pattern.
2. Prefer the simplest design that keeps data flow explicit and testable -
   apply KISS/YAGNI before adding abstraction.
3. Make dependencies point at abstractions, not concretions, at the seams that
   actually change; do not over-abstract stable code.
4. Decide error strategy up front (see principles.md): fail fast, preserve
   context, translate at boundaries.
5. Cover changed behavior with tests before considering the work done.

## Review lenses (cross-language)

- **Single responsibility** - each unit has one reason to change.
- **Open/closed & dependency inversion** - extend without editing stable code;
  depend on interfaces at volatile seams.
- **KISS / DRY / YAGNI** - no needless complexity, duplication, or speculative
  generality; clarity over cleverness.
- **Error handling** - specific errors, actionable messages, no swallowed
  exceptions, context preserved across boundaries.
- **Boundaries** - I/O, framework glue, and pure logic separated; side effects
  at the edges.
- **Dependencies** - third-party added only when it earns its keep; audited and
  pinned; no unvetted transitive risk.
- **Tests** - behavior and edge cases covered, isolated, deterministic.

## Guardrails

- Do not introduce a pattern the surrounding code does not already use without a
  reason the diff makes explicit.
- Do not abstract on the first occurrence; wait for the rule of three.
- Do not catch broad exceptions except at a real boundary (logging, cleanup,
  translation, shutdown).
- Language-specific idioms live in the branch skill, not here; this skill states
  the principle, the branch states the mechanism.

## Output budget

- Review findings first, severity-tagged (`[blocking]`/`[should]`/`[nit]`),
  each tied to the principle and the concrete location.
