---
name: refactoring
description: Improves internal structure without changing observable behavior, in small verified steps behind a characterization-test safety net. Use when extracting, renaming, moving, or simplifying code with no behavior change, or when paying down structural debt. Use code-review to find the problems and spec-workflow when behavior must change.
license: Apache-2.0
metadata:
  kind: process
  hub: software-craft
---

# Refactoring

Use when improving structure/maintainability with no behavior change.

*Quality branch of `software-craft`* - applies its principles to existing code.

## Entry Criteria
- You can state current behavior to preserve.
- You have tests (or can write characterization tests first).
- Scope is bounded to a coherent module/topic.

## Core Rules
1. No feature work in refactoring commits.
2. No bug-fix behavior changes in refactoring commits.
3. Small steps only: one logical transformation per commit.
4. Keep tests green at each step.

## Minimal Workflow
1. Diagnose smells and target area.
2. Create the plan in the current session's `context.md` (`agent-memory`).
3. Build safety net:
- characterization tests for current behavior
- at least one integration/smoke path
4. Apply transformations iteratively:
- extract/rename/move/simplify
- run tests
- commit
5. Re-verify full suite and update context docs.

## Building The Safety Net

When coverage is missing, write **characterization tests** first: tests that
assert what the code does today, bugs included. They are scaffolding, not a
specification - name them so nobody mistakes one for intended behavior.

1. Pick the seam with the widest observable surface (public method, CLI, handler).
2. Capture current output for a spread of inputs: typical, empty, boundary,
   malformed. Run the code to get the expected values; do not derive them by
   reading it - reading reproduces the same misunderstanding the test must catch.
3. Assert on observable behavior (return values, persisted state, emitted events),
   never on internal call order - that pins the structure you are about to change.
4. Verify the net actually holds: break one line on purpose and confirm a test
   fails. A green suite that stays green under mutation is not a safety net.
5. Record any behavior that looks like a bug in the plan; keep it, fix it later
   as a separate behavior change with its own spec.

Delete or promote characterization tests once real specification tests exist.

## Verification Loop (per transformation)

Run this loop for every single step; if a step cannot be verified, it is too big:

```
apply one transformation -> run the tests -> green? commit : revert and split
```

- Prefer the IDE/tool-driven version of a transformation (rename, extract,
  move) over hand editing - the tool preserves references you will miss.
- Commit each green step separately, with the transformation named in the message.
- Revert rather than debug: a red suite after one small step means the step was
  wrong, and the fastest correct move is to undo it.

## Stop Conditions

Stop and change mode when any of these become true:
- A behavior change is required -> go to `spec-workflow`, this is no longer refactoring.
- A test must be edited to stay green -> either the step changed behavior, or the
  test asserted structure. Resolve which before continuing.
- Coverage of the target area cannot be established -> strengthen tests first.
- The diff is no longer reviewable in one sitting -> split by subtopic and land
  what is already green.

## Typical Techniques
- Extract Method / Inline Method
- Introduce Parameter Object
- Extract Class / Move Method
- Replace Conditional with Polymorphism
- Remove Dead Code

## Guardrails
- If behavior must change, write/update spec first and treat it as implementation, not pure refactor.
- If test coverage is too weak, stop and strengthen tests before continuing.
- If diff becomes hard to review, split by subtopic.

## Output Budget
- Plan: <= 15 bullets.
- Each commit message: transformation intent + target.
