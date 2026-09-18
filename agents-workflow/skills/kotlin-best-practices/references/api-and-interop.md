# Kotlin API and interop decisions

Read this reference for published libraries, Java callers, JVM signatures, or
multiplatform APIs.

## Public API

- Turn on explicit API mode for a maintained library when the project supports it.
- State visibility and return/property types on public declarations. Inferred
  implementation types are not a stable contract.
- Review binary and source compatibility separately. A source-compatible default
  argument or narrower return type can still change JVM descriptors.
- Prefer a new overload or a new named API for evolution. Review generated
  constructors, `copy`, component functions, and default bridges for data classes.
- Keep opt-in annotations and deprecation migrations staged: replacement first,
  warning/error later, removal only at an announced breaking boundary.

## Java/JVM boundary

- Normalize platform nullability at the adapter edge. Avoid returning platform
  types or Java mutable collections into domain code.
- Inspect bytecode-facing names before adding `@JvmName`, `@JvmStatic`,
  `@JvmOverloads`, or wildcard annotations; each changes the Java surface.
- Avoid default-parameter-heavy Java APIs. Intentional overloads are clearer to
  Java callers and easier to evolve.
- Be cautious with inline/reified APIs: public inline bodies become part of caller
  compilation, and visibility rules constrain referenced declarations.

## Multiplatform

- Put behavior in the narrowest common source set that owns it.
- Keep platform types out of common APIs and use small adapters around `actual`
  implementations.
- Test common contracts on every supported target; a passing JVM test does not
  prove Native, JS, or Wasm behavior.
