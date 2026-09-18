# Spec-Writing Thresholds

Load this only when deciding whether a task needs a full spec or when debugging spec quality.

## Full Spec By Default
- More than one file is likely to change.
- Architecture, APIs, data flow, UX, hardware behavior, protocol behavior, or validation strategy changes.
- Several reasonable approaches exist.
- The task is expensive or risky to reverse.
- The user asked for a feature, refactor, redesign, or implementation after investigation.

## Stub Is Enough
- One obvious typo fix.
- One comment in one file.
- One narrow rename with no behavioral change.
- One tiny docs correction with no design impact.

## Failure Modes
- Coding before the spec exists.
- Spec only repeats the user's wording.
- Risks or acceptance criteria are missing.
- Implementation drifts while the spec stays stale.
- Spec includes a long ideation transcript instead of concise decisions.

Checklist:
- If unsure, use a full spec.
- If implementation changes the plan, update the spec first.
