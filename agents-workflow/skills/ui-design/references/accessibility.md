# Accessibility (WCAG 2.2) - review reference

## Contents
- POUR principles
- Practical checklist (keyboard, contrast, text, structure, feedback)
- Desktop specifics

Accessibility is a first-pass requirement, not a later cleanup. WCAG 2.2 is the
current W3C standard; target level AA. Its four principles (POUR): content must
be **Perceivable, Operable, Understandable, Robust**. Many usability heuristics
map directly onto WCAG success criteria.

## Practical checklist

**Keyboard (Operable)**
- Every action reachable and usable by keyboard alone; no keyboard traps.
- Logical focus order matching visual order; visible focus indicator.
- Standard shortcuts respected; don't override platform accessibility keys.

**Contrast & color (Perceivable)**
- Text contrast >= 4.5:1 (>= 3:1 for large text); UI/graphics >= 3:1.
- Never rely on color alone - pair with icon and/or text (also helps
  colorblind users scanning for errors).

**Text & scaling (Perceivable)**
- Respect OS text-size / zoom; layout must reflow without clipping to ~200%.
- Meaningful labels on every control; don't use placeholder text as the label.

**Structure & semantics (Robust)**
- Expose accessible name/role/state to assistive tech (native controls do this;
  custom controls must set it explicitly).
- Group related controls; associate labels with inputs.

**Feedback (Understandable)**
- Errors identified in text (not color only), announced to screen readers,
  placed near the field.
- Don't rely on timing; give control over time limits and motion.

## Desktop specifics

- Use the toolkit's accessibility API to set name/role/state on custom nodes
  (consult the toolkit documentation via `deep-research` for the concrete API).
- Ensure tab order follows the visual layout after dynamic changes.
- Test with the platform screen reader and keyboard-only, at increased text size.
