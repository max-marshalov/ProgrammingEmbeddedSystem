# Screen states, errors, and form validation - UX reference

## Contents
- The five states every screen needs
- Error prevention (highest leverage)
- Error messages
- Form validation
- Loading and empty states

## The five states every screen needs

Design all of these before implementation; missing states are the most common
UI defect:
1. **Empty** - no data yet. Explain why and give the next action (CTA), not a
   blank panel.
2. **Loading** - work in progress. Show it for anything over ~1 s; use
   skeletons/spinners; keep the UI responsive (toolkit skill covers threading).
3. **Populated** - the normal, data-present state.
4. **Partial** - some data, some missing/degraded (e.g. offline, slow source).
5. **Error** - the operation failed. See below.

## Error prevention (do this first)

The best design prevents the error instead of handling it:
- Constrain input: pickers, ranges, masks, dropdowns over free text.
- Safe defaults; disable actions that aren't currently valid.
- Confirm destructive or irreversible actions, or make them undoable.
- Cross-field rules enforced before commit (e.g. end date after start date).

## Error messages

- Plain language: what happened, why, and the next step. No raw codes/stack
  traces as primary text (offer details on demand).
- Placed near the cause (the field, not a distant banner).
- Constructive and blameless tone; never "invalid input" alone.
- Icon + text + color together, so meaning survives without color.

## Form validation

- Prefer **inline validation**: validate when the user leaves a field and show
  the indicator next to it, so errors are fixed immediately.
- Don't validate a field before the user has finished it the first time
  (no premature red while typing).
- On submit, move focus to the first error and summarize what to fix.
- Distinguish errors (red), warnings (yellow), success (green) - each with an
  icon, never color alone.

## Loading and empty states

- Empty state is an opportunity: onboarding hint + primary action.
- Show loading until data or an error resolves; never leave a dead blank screen.
- For long tasks, show progress and (where possible) allow cancel.
