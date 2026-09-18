# Usability heuristics (Nielsen) - evaluation reference

## Contents
- How to run a heuristic evaluation
- The 10 heuristics with UI checks
- Severity rating

Jakob Nielsen's 10 heuristics (1994, still the standard checklist) are broad
rules of thumb for spotting where users get lost, frustrated, or surprised.
They apply equally to desktop, web, and mobile.

## How to run a heuristic evaluation

1. Pick the flows/screens under review and the target user.
2. Walk each screen against all 10 heuristics below; log each issue with:
   screen location, the heuristic violated, why it hurts the user.
3. Rate severity (below); sort findings severity-first.
4. Prefer prevention fixes over message fixes.
Two or three passes by different evaluators catch far more than one.

## The 10 heuristics with concrete UI checks

1. **Visibility of system status** - Show current state and progress within a
   reasonable time. Check: loading indicators for >1 s waits, selection/focus is
   visible, saved/unsaved state is shown, sync/connection status surfaced.
2. **Match between system and the real world** - Speak the users' language,
   follow real-world conventions, natural/logical order. Check: no internal
   jargon or error codes as primary text; icons match their meaning; ordering
   matches user expectations.
3. **User control and freedom** - Provide clearly marked exits, undo, redo,
   cancel. Check: destructive actions are reversible or confirmed; modal dialogs
   have cancel; long operations are cancellable.
4. **Consistency and standards** - Follow platform conventions; the same word,
   icon, or action means the same thing everywhere. Check: standard shortcuts,
   button order, terminology; no two labels for one concept.
5. **Error prevention** - Eliminate error-prone conditions or confirm before
   commit. Check: constrain inputs (pickers, ranges, masks); disable invalid
   actions; safe defaults; guard destructive/irreversible actions. This is the
   highest-leverage heuristic - see states-and-errors.md.
6. **Recognition rather than recall** - Make objects, actions, options visible;
   don't force memory across steps. Check: show selected values, recently used,
   inline hints; carry context between steps.
7. **Flexibility and efficiency of use** - Accelerators for experts, defaults
   for novices. Check: keyboard shortcuts, bulk actions, saved views - none of
   which block first-time users.
8. **Aesthetic and minimalist design** - No irrelevant or rarely needed content
   competing with the essential. Check: clear visual hierarchy; primary action
   obvious; progressive disclosure of advanced options.
9. **Help users recognize, diagnose, recover from errors** - Plain-language
   messages: what happened, why, what to do next; no error codes alone. Check:
   message placed near the cause; suggests the fix; never blames the user.
10. **Help and documentation** - Ideally none needed; when needed, make it
    searchable, task-focused, concrete. Check: contextual help, tooltips,
    discoverable docs.

## Severity rating

Rate each finding to prioritise fixes:
- **[blocking]** - prevents task completion or causes data loss.
- **[should]** - major friction, frequent or high-impact.
- **[nit]** - minor/cosmetic, low frequency.

Weigh frequency x impact x persistence. Fix blocking and high-frequency
issues first.
