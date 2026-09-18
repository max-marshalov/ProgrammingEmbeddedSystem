# Testing discipline - reference

## Contents
- What to test
- Test doubles
- Structure and isolation
- Coverage that means something

Language-independent; the branch skill names the framework and idioms.

## What to test

- **Behavior, not implementation** - assert on observable outputs and effects,
  not private internals, so refactors don't break tests spuriously.
- **Edge cases** - empty inputs, boundaries, special characters, large inputs,
  concurrency, failure paths. These are where bugs live.
- **Changed behavior** - every behavior change ships with a test that would fail
  without the change.

## Test doubles

- Prefer real objects and in-memory fakes over mocks where practical; mock only
  slow, non-deterministic, or external boundaries (network, clock, filesystem).
- Fakes at injected seams (see principles.md) keep tests fast and deterministic
  without brittle mock-heavy setups.

## Structure and isolation

- One logical behavior per test; a failing test should name the defect.
- Tests independent and order-independent; no shared mutable state across tests.
- Deterministic: control time, randomness, and external state explicitly.
- Arrange-Act-Assert (or Given-When-Then) keeps intent readable.

## Coverage that means something

- Coverage is a floor, not a goal - 100% line coverage can still miss the
  branch that fails. Target the risky and changed paths.
- Include at least one failure-path test per boundary (error, timeout, retry).
- Fast unit tests for logic; a thin layer of integration tests for the seams;
  end-to-end only for the critical flows.
