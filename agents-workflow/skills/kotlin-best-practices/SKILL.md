---
name: kotlin-best-practices
description: Writes, reviews, and refactors production Kotlin for JVM, Android, server, library, and multiplatform code. Use for Kotlin nullability, coroutines and Flow, DSL/API design, Java interop, Gradle Kotlin builds, testing, and compatibility; do not use for compiler implementation internals.
license: Apache-2.0
metadata:
  kind: technology
  hub: software-craft
---

# Kotlin Best Practices

Language branch of `software-craft`: apply its design principles, then use this
skill for Kotlin semantics, APIs, tooling, and concurrency.

## Default Approach

1. Read `build.gradle.kts`, version catalogs, source sets, compiler options, and
   nearby Kotlin before choosing APIs or language features.
2. Preserve the project's Kotlin, JVM, Android, and coroutine versions; do not
   introduce preview/experimental features without an explicit requirement.
3. Make invalid states hard to represent, ownership visible, cancellation
   cooperative, and public APIs stable before optimizing allocation or syntax.

## Language And API Choices

- Prefer `val`, immutable/read-only interfaces, data classes for value-shaped
  data, and sealed hierarchies for closed result/state models.
- Express absence with nullable types; use safe calls, Elvis, and early returns.
  Treat `!!` as an invariant assertion that needs a nearby proof.
- Use `when` exhaustively for sealed types/enums. Avoid `else` when listing all
  cases lets the compiler detect newly added variants.
- Prefer named/default parameters and top-level or extension functions when they
  improve call-site clarity. Avoid extensions that hide I/O, mutation, or cost.
- Use scope functions by intent and keep them shallow; nested `this`/`it` scopes
  are a readability defect, not an idiom.
- For public libraries, declare visibility and public return/property types,
  document contracts with KDoc, and use explicit API mode when supported.
- Read [references/api-and-interop.md](references/api-and-interop.md) for Java,
  JVM ABI, multiplatform, inline, value-class, and published-library work.

## Module And Design Patterns

- Organize packages by domain/capability. Keep file names meaningful and avoid
  utility-object dumping grounds; top-level declarations are first-class.
- Inject clocks, dispatchers, I/O, and platform services at boundaries. Keep
  domain transformations pure where practical.
- Prefer composition and small interfaces at volatile boundaries. Do not create
  an interface solely to mirror every concrete class.
- Validate constructor/factory invariants once. Expose read-only state and keep
  mutable collections private.
- Separate platform-specific adapters from common code; `expect`/`actual` is a
  platform boundary, not a general dependency-injection mechanism.

## Error Handling And Safety

- Use exceptions for exceptional failures and domain result/sealed types for
  expected alternatives. Use nullable return only when absence is the result.
- Never swallow `CancellationException`; rethrow it when catching broad failures.
- Catch at recovery, translation, logging, or process boundaries. Preserve the
  original cause and add domain context once.
- Use `use` for `Closeable` resources and `try/finally` for other ownership.
- Treat Java platform types as unsafe input: declare explicit Kotlin types,
  validate nullability at the boundary, and do not spread `T!` assumptions.

## Coroutines And Flow

- Use structured concurrency: work belongs to a scope whose owner cancels it.
  Avoid `GlobalScope` and unowned, fire-and-forget jobs.
- Make suspend APIs main-safe; move blocking or CPU work to an injected/selected
  dispatcher at the owning boundary. Do not scatter dispatcher switches.
- Propagate cancellation and timeouts. Use `supervisorScope` only when sibling
  failures are intentionally independent and individually handled.
- Prefer cold `Flow` for streams, `StateFlow` for observable state, and
  `SharedFlow` for broadcasts. Define replay, buffering, and overflow semantics.
- Protect shared mutable state with confinement, immutable snapshots, `Mutex`,
  actors/channels, or atomics chosen from the actual contention model.
- Read [references/coroutines-and-testing.md](references/coroutines-and-testing.md)
  whenever the change launches jobs, exposes Flow, or tests asynchronous code.

## Environments And Toolchain

- Use the Gradle wrapper and Kotlin DSL already present. Configure compiler
  options through typed `compilerOptions`, not ad-hoc task string arguments.
- Align Java toolchain and Kotlin `jvmTarget`; preserve `languageVersion` and
  `apiVersion` unless the task explicitly upgrades them.
- Use official Kotlin formatting conventions and the project's formatter/linter.
  Do not add ktlint, detekt, Kover, or ABI tooling without authorization.
- Run the narrow module tests first, then the repository's normal `check` task.

## Testing Expectations

- Test public behavior, boundary values, null/empty cases, failure mapping,
  cancellation, and Java/platform interop where exposed.
- Use the project's test framework. For coroutines, use `runTest`, virtual time,
  and injected dispatchers; never use wall-clock sleeps for ordering.
- For Flow, assert finite emissions or cancel collection explicitly; test replay,
  conflation/buffering, completion, and upstream failure where contractual.
- Add compile/API/ABI tests for libraries when signatures or generated JVM names
  matter. Snapshot ABI changes only after reviewing the semantic impact.

## Review Checklist

- No unjustified `!!`, platform-type leak, mutable public collection, or unsafe cast.
- No unowned coroutine, swallowed cancellation, blocking call on a constrained dispatcher, or hanging Flow test.
- `equals`/`hashCode`, data/value-class identity, and sealed exhaustiveness match domain semantics.
- Java-facing names, overloads, wildcards, defaults, and nullability are intentional.
- Public signatures and compatibility are explicit; changed behavior has deterministic tests.
- Build targets, compiler options, opt-ins, and source-set placement match the repository.

## References

- Evidence and source cards: [references/official-kotlin-guidance.md](references/official-kotlin-guidance.md)
- Published API and interop details: [references/api-and-interop.md](references/api-and-interop.md)
- Coroutine and Flow testing: [references/coroutines-and-testing.md](references/coroutines-and-testing.md)
