# Kotlin official guidance — source cards

Research date: 2026-09-18. Use the version pinned by the target project; current
documentation examples may show newer syntax or library releases.

## Sources

| # | Primary source | Trust | Used for |
|---|---|---|---|
| K1 | [Kotlin coding conventions](https://kotlinlang.org/docs/coding-conventions.html) | T1 | organization, naming, library API declarations, platform types |
| K2 | [Kotlin null safety](https://kotlinlang.org/docs/null-safety.html) | T1 | nullable types, safe access, NPE boundaries |
| K3 | [Kotlin coroutines basics](https://kotlinlang.org/docs/coroutines-basics.html) | T1 | scopes, parent/child lifetimes, structured concurrency |
| K4 | [kotlinx-coroutines-test API](https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-test/) | T1 | `runTest`, virtual time, test dispatchers |
| K5 | [Library authors' guidelines](https://kotlinlang.org/docs/api-guidelines-introduction.html) | T1 | API simplicity, predictability, documentation, compatibility |
| K6 | [Backward compatibility guidelines](https://kotlinlang.org/docs/api-guidelines-backward-compatibility.html) | T1 | explicit types, overload evolution, ABI hazards |
| K7 | [Gradle compiler options](https://kotlinlang.org/docs/gradle-compiler-options.html) | T1 | typed DSL, option precedence, JVM target validation |
| K8 | [Scope functions](https://kotlinlang.org/docs/scope-functions.html) | T1 | intent-based use and nesting warning |
| K9 | [Kotlin idioms](https://kotlinlang.org/docs/idioms.html) | T1 | data classes, defaults, collections, expression idioms |

## Confirmed findings

- Kotlin's type system carries nullability, but NPEs remain possible through
  explicit `!!`, initialization hazards, and Java platform types [K2].
- Public expressions backed by platform types need explicit Kotlin types to stop
  unsafe inferred types leaking across an API [K1].
- Coroutines form parent/child lifetimes; parent completion waits for children and
  cancellation propagates through the scope hierarchy [K3].
- Coroutine tests should use `runTest` and its scheduler-controlled dispatchers;
  test utilities belong only in test sources [K4].
- Library APIs should minimize mental complexity, remain predictable, document
  behavior, and treat backward compatibility as a design concern [K5].
- Adding default parameters or changing return types can break JVM binary
  compatibility even when Kotlin source still recompiles [K6].
- Compiler options have extension, target, and task scopes; lower scopes override
  higher ones, so central configuration avoids accidental divergence [K7].
- Scope functions overlap semantically and can become misleading when nested or
  chained; choose by intent and local convention [K8].
