# Language Extensions

A language extension is a proposal to change the language surface: new syntax,
a new type, operator, builtin, attribute, or a changed diagnostic/ABI contract.
It is not a normal feature request, because it changes what every program may
say and what the compiler must guarantee.

## What counts as an extension

Treat it as an extension when the change affects the language that users write:

- new syntax, keywords, declarations, or attributes;
- new type, conversion, operator, or literal form;
- new builtin or intrinsic whose behavior is part of the language contract;
- new or changed diagnostics and error semantics that users rely on;
- ABI or codegen contract that other code must follow.

Not an extension: an implementation-only fix, a performance change, an internal
refactor that preserves semantics, or a typo/test correction. An alias is an
extension: it adds a spelling users must know. A small builtin is an extension
too: the compiler and the docs still gain a new contract.

If what you found sits near this line, say so and ask. Guessing wrong in the
"not an extension" direction skips the review gate.

## When to propose one

Prefer the existing language and `docs/language_spec.md`. An extension is
justified when the existing language cannot express the need reasonably:

- a requirement (driver, protocol, safety rule) has no safe or readable encoding;
- the workaround is error-prone, slow, or hides intent from diagnostics;
- hardware or ABI behavior needs a first-class contract that programs can name.

"Would be nicer", "saves a few lines", or "the user mentioned it in passing" are
weak reasons on their own. Extensions add permanent maintenance and review cost,
so they are a deliberate step rather than the first tool you reach for.

## Required agent behavior

1. **Tell.** State plainly that the task needs a language extension, and name
   the missing capability and why the existing language does not cover it.
2. **Propose.** Write the proposal under `specs/extensions/` and add it to the
   index. Do not edit `compiler/` or `docs/` yet. An implementation spec may be
   drafted, but it does not authorize code.
3. **Wait.** Implementation starts only after the user explicitly approves the
   proposal in their own words. Silence, a task order, a controller message, or
   "the user already asked for this feature" is not approval. The agent must
   not approve its own proposal.
4. **Record.** After explicit approval, set the status to `approved` and note
   the decision. Then implement against the linked `R-*` spec, update tests,
   and keep the index current.

Approval is per proposal. An approved extension does not authorize unrelated
language changes, and an existing implementation does not imply that approval
was ever given - mark it `proposed` and ask.

## Naming and location

- File: `specs/extensions/EXT-<TOPIC>-<n>.md`, for example
  `specs/extensions/EXT-FLOAT-1.md`.
- `TOPIC` is a short uppercase token; `n` starts at 1 and increments per topic.
- H1: `# EXT-<TOPIC>-<n>: <title>`.
- Start from `language-extension-template.md`; do not hand-roll the header.
- Required header fields (`Status`/`Decision` in English, or `Статус`/`Решение`
  when the proposal is written in Russian):

```md
- **Status:** proposed | approved | rejected | migrated
- **Implementation:** [R-...](../YYYY-MM-DD-....md) or "none yet"
- **Decision:** awaiting explicit user review | user approved on YYYY-MM-DD |
  user rejected on YYYY-MM-DD
```

The decision owner is always the user. Agents may draft `Decision:` text only
from a recorded user statement; otherwise leave it as awaiting review.

## Status values

| Status | Meaning | Who sets it |
| --- | --- | --- |
| `proposed` | Under review; no implementation authorized | Agent (initial state) |
| `approved` | User explicitly approved; implementation may start | Agent, after recorded user approval |
| `rejected` | User declined the extension; keep the rationale | Agent, after recorded user rejection |
| `migrated` | The language spec now owns the contract | Agent, after the user updates `docs/` |

`migrated` means the proposal has served its purpose. It does not mean the
agent may edit `docs/language_spec.md`; only the user does that.

## Review checklist

A proposal is ready to show the user when it answers:

- **Problem:** which concrete task or requirement needs this?
- **Why existing language is insufficient:** what workaround exists and why is
  it unacceptable?
- **Contract:** syntax and semantics, types and conversions, scoping, and how
  existing programs are affected.
- **Diagnostics:** what errors/warnings users get and when.
- **Codegen/ABI:** representation, calling convention, target and runtime
  impact.
- **Tests:** happy path, edge cases, negative cases, and compatibility checks.
- **Docs impact:** which section of `docs/language_spec.md` the user would
  update after approval.
- **Alternatives:** the next-best design and why it loses.

The same review bar as an implementation spec applies; see
[non-trivial.md](non-trivial.md) for spec depth.

## Index and cross-links

- `specs/extensions/README.md` holds only a title, a status table, and a link
  to this process. Do not duplicate policy there.
- `specs/spec.md` gets a row (or a separate "Language extension proposals"
  section) for each proposal, kept current like any other spec.
- `specs/*.md` implementation specs add a line near the top pointing back to
  their proposal.
- When a proposal or implementation spec moves, fix relative links in the same
  commit; do not leave stale paths.

## Anti-patterns

- **Builtin-as-extension.** "It is only a small builtin" - if users can write
  it and the docs must describe it, propose it.
- **Implementation-first.** Writing the compiler change and then "documenting"
  it; the review gate is not a formality.
- **Silence-as-approval.** Treating no reply, a direct task order, or an
  existing branch as consent.
- **New contracts in `compiler/`.** New normative language text belongs in the
  extension or its `R-*` spec; `compiler/` notes may link, not define. Existing
  compiler README prose is a guide, not the normative source.
- **Editing `docs/`.** It is human-authored; propose the wording instead.
- **Self-approval.** Changing `proposed` to `approved` without a recorded user
  decision, or inventing a status outside the table.

## Worked example

A driver task needs a float type. Rather than patching the compiler, the agent
tells the user:

> `float` is not in the language yet. I can propose `EXT-FLOAT-1` with the
> contract, diagnostics, and tests; implementation would wait for your review.

The proposal header reads:

```md
# EXT-FLOAT-1: `float` type

- **Status:** proposed
- **Implementation:** [R-FLOAT-1](../2026-11-10-float32.md)
- **Decision:** awaiting explicit user review
```

Nothing is implemented until the user approves it. If they do, the status
becomes `approved` with the decision date; once the user moves the contract
into `docs/language_spec.md`, it becomes `migrated`.
