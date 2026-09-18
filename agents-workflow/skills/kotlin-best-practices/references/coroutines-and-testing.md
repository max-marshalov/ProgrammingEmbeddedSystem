# Coroutines, Flow, and deterministic tests

## Ownership

- Every launched coroutine needs a scope owner whose lifetime is visible.
- Prefer `coroutineScope` for coupled child work and `supervisorScope` only for
  explicitly independent failure domains.
- Treat cancellation as control flow. Cleanup belongs in `finally`; suspending
  cleanup may need a narrowly scoped non-cancellable context.

## Dispatchers and blocking work

- Inject dispatchers or an execution abstraction when tests or platform policy
  need control. Avoid hard-coded `Dispatchers.IO` throughout domain code.
- Switching context does not make an API cancellable if the underlying blocking
  call ignores interruption; document or adapt that boundary.
- Avoid `runBlocking` inside suspend code and production request/UI paths.

## Flow contracts

- State whether a flow is cold/hot, finite/infinite, replaying, conflated, and
  which failures/completion signals consumers observe.
- Place `flowOn` with awareness that it changes upstream execution and introduces
  a channel boundary. Do not assume it changes the collector context.
- Bound buffers and choose overflow behavior from domain semantics; silent loss
  must be an explicit contract.

## Tests

- Use one `TestCoroutineScheduler` for cooperating test dispatchers.
- Use `runCurrent`, `advanceTimeBy`, or `advanceUntilIdle` to express scheduling;
  avoid real sleeps and race-prone timing assertions.
- Replace `Dispatchers.Main` only within a test lifecycle and restore it reliably.
- For infinite flows, collect in a child job and cancel it, or take a finite number
  of values. Assert both values and termination/cancellation behavior.
