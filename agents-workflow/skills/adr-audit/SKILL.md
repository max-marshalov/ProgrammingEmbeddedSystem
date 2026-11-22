---
name: adr-audit
description: Analyses an existing codebase and produces retroactive Architecture Decision Records, one file per decision in adrs/, covering module structure, communication protocols, technology choices, data persistence, threading model, and build/packaging. Use when the rationale behind an existing architecture is undocumented, when onboarding needs the 'why' behind the code, or when a decision must be recorded before it is changed.
license: Apache-2.0
metadata:
  kind: process
---

# ADR Audit

Reconstructs the rationale behind an existing architecture as Architecture
Decision Records: one file per decision in `adrs/`. The decisions already exist -
in the code, not in prose. This skill makes them explicit and reviewable.

Load a reference only when that step is in play:
- ADR file template, index template, per-ADR quality checklist:
  [references/adr-templates.md](references/adr-templates.md)
- What to scan a codebase for, by category:
  [references/decision-categories.md](references/decision-categories.md)

Related: `code-review` (deep audit gives the mental model), `spec-workflow`
(planned change, not recorded decision), `project-workflow` (mechanisms and
contracts describe *how it works*; an ADR records *why it was chosen*).

## What qualifies as an architecturally significant decision

Write an ADR when a decision does one of these:

| Criterion | Example |
|---|---|
| Shapes module structure | server/client/core split; monorepo vs multi-repo |
| Fixes inter-process communication | ZeroMQ, REST, WebSocket, gRPC, raw TCP |
| Commits the technology stack | UI framework and backend in one process; language version |
| Fixes data persistence | JDBC + SQLite, no ORM, flat files |
| Fixes the concurrency model | thread-per-node; UI-thread isolation; actor per socket |
| Binds external hardware | UART protocol; a specific device frame format |
| Shapes testability | simulator nodes instead of real hardware |
| Fixes build and packaging | multi-module build; fat JAR; native packaging |
| Forecloses future options | a transport shared by two languages |

Do **not** write one for implementation details, naming, formatting, or anything
changeable inside a single class without ripple effect.

## Process

1. **Scan with an ADR lens.** Run the Orient phase of
   [the deep-audit reference](../code-review/references/deep-audit.md), and keep a
   decision backlog as you read. For each candidate ask: was this a conscious
   choice or an accident (both can be worth recording), what was the implicit
   rejected alternative, and what now depends on it? Keep the backlog in the
   current session's `context.md` (`agent-memory`) before writing any ADR.
2. **Prioritise.** High = affects every module or every developer; medium = one
   subsystem or one important non-functional quality; low = well-contained but
   worth the context. Write highest impact first.
3. **Write each ADR** from the template. One ADR = one decision. File name
   `adrs/ADR-YYYYMMDD-<slug>.md`; legacy `NNNN-*.md` files (IDs `ADR-NNNN`) are frozen.
4. **Cross-link.** The consequences of one ADR are often the context of the next;
   add a `Related` section both ways.
5. **Index.** Run `python skills/adr-audit/scripts/adr_index.py`; never edit the
   generated `adrs/INDEX.md`.

## Writing rules

- Full sentences, active voice, present tense. No bullet fragments.
- **Context** is value-neutral: forces, constraints, and facts only - never
  judgement about the people who decided.
- **Decision** starts with "We use..." or "We chose..." and explains *why this
  option over the others*, not just what it is.
- **Consequences** lists positive, negative, and neutral outcomes honestly. This
  is the section future developers actually need.
- At least two options appear under Considered Options, even when one was
  trivially wrong - a decision with no alternative was not a decision.
- A reversed decision keeps its ADR, marked `Superseded by ADR-YYYYMMDD-<slug>`
  (or legacy `ADR-NNNN`); the replacement is a new file. Never edit history out.

## Evidence rule

An ADR reconstructs rationale; it must not invent it. For each claim:

- Cite the code, config, or commit that shows the decision is real
  (`src/.../Transport.java`, `pom.xml`, the commit that introduced it).
- Where the *reason* is not recoverable from the repository, say so in the
  Context section ("the record does not show why X was chosen over Y") instead
  of producing a plausible story. A confident invented rationale is worse than
  an acknowledged gap, because the next engineer will act on it.
- Mark a reconstructed rationale as `Status: Accepted (reconstructed)` when no
  contemporaneous evidence exists.

## Review Checklist

Per ADR, before it is done:

- [ ] Title is a short imperative phrase, not a question or a noun.
- [ ] Status is set, and supersession links resolve.
- [ ] Context explains why a decision was needed, is value-neutral, and cites evidence.
- [ ] At least two options considered; rejections have reasons.
- [ ] Decision is active voice and justifies the choice.
- [ ] Consequences include at least one negative outcome.
- [ ] No implementation detail that belongs in a code comment.
- [ ] Unrecoverable rationale is marked as such, not invented.
- [ ] `adr_index.py` run; generated `adrs/INDEX.md` left uncommitted.

## Guardrails

- **One ADR for everything** is the most common failure: "we use Java, Spring,
  ZeroMQ, a UI toolkit and JDBC" is five ADRs.
- An ADR records a decision already taken. Something not yet built is a proposal -
  that belongs in `spec-workflow`, not in `adrs/`.
- Do not restate the code. If the ADR reads like a class summary, the decision is
  missing.
- Do not mass-produce ADRs on first contact with a codebase; write the
  high-impact ones, then add one whenever a decision is about to change.
