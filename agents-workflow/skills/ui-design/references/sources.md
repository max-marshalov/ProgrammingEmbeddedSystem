# UI design - source cards

Trust tiers: T1 official/standards body, T2 recognized authority.

| # | Source | Trust | Used for |
|---|---|---|---|
| 1 | Nielsen Norman Group - 10 Usability Heuristics for UI Design (nngroup.com/articles/ten-usability-heuristics) | T2 | The 10 heuristics; heuristic evaluation method |
| 2 | W3C - WCAG 2.2 (w3.org/TR/WCAG22) | T1 | Accessibility success criteria, POUR, level AA targets |
| 3 | NN/g - 10 Design Guidelines for Reporting Errors in Forms (nngroup.com/articles/errors-forms-design-guidelines) | T2 | Error messages, inline validation guidance |
| 4 | NN/g - Error-Message Guidelines / Preventing User Errors | T2 | Error prevention as highest-leverage heuristic |
| 5 | Material Design - Errors pattern (m2.material.io) | T2 | Error state patterns, color+icon+text |
| 6 | Aligning Nielsen's Heuristics with WCAG 2.2 (rightbadcode.com) | T2 | Heuristic <-> WCAG mapping |

Notes:
- Nielsen's heuristics are toolkit- and platform-independent; apply to desktop,
  web, mobile alike.
- When adding a toolkit branch (e.g. Qt/PySide, Swing, web), keep UX decisions
  here and put only framework mechanics in the branch skill; add framework-
  specific accessibility API sources to that branch's own references.
