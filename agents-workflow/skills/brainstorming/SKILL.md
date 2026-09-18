---
name: brainstorming
description: Generate several alternative implementation approaches and compare tradeoffs before coding. Use when a task has multiple plausible designs - under-specified, cross-cutting, risky, architectural, protocol, performance, security, or hardware decisions.
license: Apache-2.0
metadata:
  kind: process
---

# Brainstorming

Use when the task must widen options before choosing one.

## Workflow
1. **Frame**: write one `How might we...` question, constraints, success criteria, and worst failure mode.
2. **Step back**: name the general problem class, then return to this repo's concrete case.
3. **Context**: gather only the repo/spec evidence needed to avoid naive options.
4. **Diverge**: produce 4-6 genuinely different options.
5. **Force variation**: vary at least two axes such as minimal/refactor/replacement, sync/async, host/firmware, policy/mechanism, generated/user code, build/buy/borrow.
6. **Verify**: apply chain-of-verification plus one of red-team, pre-mortem, self-consistency, or six-perspective review to the top 2-3 options.
7. **Converge**: recommend exactly one path, residual risks, reversal conditions, and next action.

## Required Option Mix
- One conservative option.
- One aggressive option.
- One option targeted at the worst failure mode.
- No cosmetic duplicates.

## Candidate Fields
Each option gets one short bullet for:
- Core idea.
- Mechanism.
- Where it lives.
- Why it could win.
- Failure modes.
- Reversibility.
- Verification.
- Cost class.

## References
- Technique cues: `skills/brainstorming/references/techniques.md`.
- Put final alternatives into the active spec's "Alternatives Considered" section.
- Record rejected options and winner rationale in `agent-memory/.../reasoning.md`.

## Guardrails
- Do not code during divergence.
- Do not converge before 4-6 options exist.
- Do not skip repo context.
- Do not skip verification for the favored option.
- Flag high-risk options that touch vendor/generated code, USB descriptors, clocks, crypto, or license/session state.

## Output Budget
- Default: 4 options, 1 line per candidate field.
- Use 6 options only for high-risk architecture decisions.
- Keep verification notes to 3-6 bullets.
