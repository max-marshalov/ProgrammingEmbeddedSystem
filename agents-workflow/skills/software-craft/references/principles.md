# Design principles - reference

## Contents
- SOLID
- KISS / DRY / YAGNI
- Error-handling strategy
- Dependencies and boundaries

Language-independent. The branch skill (python/java/...) states how each is
expressed idiomatically; this file states the principle and when it applies.

## SOLID

- **S - Single Responsibility** - a unit has one reason to change. Split a
  module that changes for unrelated reasons.
- **O - Open/Closed** - open to extension, closed to modification. Add behavior
  without editing stable, tested code (strategy, polymorphism, config).
- **L - Liskov Substitution** - a subtype must be usable anywhere its base is
  expected without surprising the caller. Broken by strengthening preconditions
  or weakening postconditions.
- **I - Interface Segregation** - no client should depend on methods it does not
  use. Prefer several focused interfaces over one fat one.
- **D - Dependency Inversion** - depend on abstractions, not concretions.
  High-level policy should not import low-level detail directly - inject it.

Apply SOLID at seams that actually change. Over-applying it to stable code adds
indirection with no payoff (violates KISS/YAGNI).

## KISS / DRY / YAGNI

- **KISS** - the simplest design that works; clarity over cleverness.
- **DRY** - one authoritative place for each piece of knowledge; but do not
  deduplicate incidental similarity (that couples unrelated code). Rule of
  three: abstract on the third occurrence, not the first.
- **YAGNI** - build what the task needs now, not a speculative framework.

## Error-handling strategy

- **Fail fast** on programmer errors and violated invariants; do not limp on.
- **Specific over generic** - raise/throw the narrowest meaningful error with an
  actionable message; never swallow.
- **Preserve context** - wrap-and-rethrow with the cause; do not lose the
  original trace.
- **Translate at boundaries** - convert low-level errors to domain errors at the
  layer edge, so callers do not depend on internals.
- **Don't use exceptions for normal control flow** when a branch or sentinel is
  clearer.

## Dependencies and boundaries

- Separate pure logic from I/O, framework glue, and entry points; push side
  effects to the edges. Pure cores are testable without mocks.
- Inject dependencies at volatile seams (DB, network, clock, filesystem) so they
  can be faked in tests.
- Add a third-party dependency only when it materially improves correctness,
  interoperability, or maintenance; audit and pin it; watch transitive risk
  (Dependabot/Snyk/OWASP-style scanning).
- Keep public API surfaces small and stable; changing them is a contract change.
