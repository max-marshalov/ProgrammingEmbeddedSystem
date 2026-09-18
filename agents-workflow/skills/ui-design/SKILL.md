---
name: ui-design
description: Design and review user interfaces at the discipline level - usability heuristics, accessibility (WCAG), error prevention, error messages, form validation, interaction and screen states, and visual hierarchy - independent of toolkit. Use when designing or reviewing any UI/UX, checking a screen or form for usability, validation, or accessibility problems, or deciding UX behavior; use an installed vendor branch for web motion or deep-research for framework specifics.
license: Apache-2.0
metadata:
  kind: discipline
  hub: project-workflow
---

# UI Design

The UX/UI discipline hub: toolkit-independent principles and review lenses for
any interface. For framework mechanics, branch to the toolkit skill after
settling the UX. Behavior described here becomes contracts/screens in
`project-workflow`.

Load a reference only when that area is in play:
- Usability review lenses (Nielsen) + heuristic evaluation: [references/heuristics.md](references/heuristics.md)
- Accessibility (WCAG 2.2, keyboard, contrast, screen readers): [references/accessibility.md](references/accessibility.md)
- Errors, empty/loading states, forms and validation UX: [references/states-and-errors.md](references/states-and-errors.md)
- Curated source cards: [references/sources.md](references/sources.md)

## Toolkit branches

Settle UX here, then apply the toolkit skill for framework specifics:

| Platform / toolkit | Branch skill |
|---|---|
| Desktop toolkits, including JavaFX | No toolkit skill installed; use `deep-research` for APIs |
| Qt/PySide/PyQt, Swing, web (React/Vue), ... | none yet - create with `skill-forge` as a branch (see `skills/AUTHORING.md`) |

Pair with `software-craft` for implementation principles and an installed
language branch such as `kotlin-best-practices` when it matches the codebase.

## Default approach

1. Name the user goal and the primary path to it before drawing anything.
2. Design the **states** of every screen up front: empty, loading, populated,
   partial, error (see states-and-errors.md). Missing states are the most
   common defect.
3. Prevent errors before handling them: constrain input, use safe defaults,
   confirm destructive actions.
4. Keep one interaction pattern per problem across the app; match platform
   conventions rather than inventing.
5. Make it operable by keyboard and readable by assistive tech from the start -
   accessibility is not a later pass.

## Review lenses (fast heuristic pass)

Run these against any screen; details and per-item WCAG links in the references.

- **Visibility of status** - system state and progress are always shown.
- **Match the real world** - user language, natural order, familiar concepts.
- **User control** - undo/redo, cancel, clear exits; nothing traps the user.
- **Consistency & standards** - platform conventions; same word = same thing.
- **Error prevention** - constrain, default, confirm before commit.
- **Recognition over recall** - options visible; don't make users remember.
- **Flexibility** - shortcuts for experts without blocking novices.
- **Aesthetic & minimalist** - no competing noise; clear visual hierarchy.
- **Error recovery** - plain-language messages that say what and how to fix.
- **Help & documentation** - discoverable, task-focused when needed.
- **Accessibility** - keyboard path, focus order, contrast, labels, text scaling.

## Guardrails

- Do not ship a screen without its error and empty states designed.
- Do not rely on color alone to signal meaning (icon + text + color).
- Do not block the UI thread; show progress for anything over ~1 s (toolkit
  skill covers the threading mechanics).
- Do not invent controls when a platform-standard one exists.
- Record the resulting behavior as EARS contracts and screen docs via
  `project-workflow`; this skill decides UX, it does not track project docs.

## Output budget

- Heuristic review: findings first, grouped by lens, severity-tagged
  (`[blocking]`/`[should]`/`[nit]`), each with the concrete screen location.
