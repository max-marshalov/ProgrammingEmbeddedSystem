# Domain Skill Template

Use this template when creating a new technology/language/framework best-practices skill.
Copy the scaffold below into `skills/<name>/SKILL.md` and fill in every `<!-- ... -->` placeholder.
Delete placeholder comments before committing.

---

```markdown
---
name: <kebab-case-skill-name>
description: "Apply this skill when <!-- one-sentence trigger: writing / reviewing / debugging -->.
Use it for <!-- what kind of codebase / version --> to enforce <!-- 3-5 key properties -->."
---

# <!-- Human-readable title: e.g. "Go Best Practices" -->

<!-- One sentence: what this skill keeps under control and why it matters. -->

## Default Approach

1. Read the surrounding code first and follow the repo's existing style,
   package layout, and naming conventions.
2. Prefer the simplest design that keeps <!-- core property, e.g. data flow --> explicit
   and easy to test.
3. Optimize for readability and correctness before <!-- anti-goal, e.g. micro-optimization -->.

## Language And API Choices

- <!-- Idiomatic data-carrier / struct type -->
- <!-- Preferred error type / pattern -->
- <!-- Standard library first rule -->
- <!-- Version-specific idiom note -->
- <!-- Key stdlib package preference -->

## Module And Design Patterns

- <!-- How to structure packages / modules -->
- <!-- Preferred composition pattern -->
- <!-- Interface / abstraction guidance -->
- <!-- Constructor / init discipline -->
- <!-- State and mutability rule -->

## Error Handling And Safety

- <!-- How to create and propagate errors -->
- <!-- When to panic / abort vs. return error -->
- <!-- Resource cleanup (defer, context, etc.) -->
- <!-- Logging vs. error discipline -->

## Concurrency <!-- or: Async / Parallelism -->

- <!-- Default stance (sync first, async when needed) -->
- <!-- Preferred concurrency primitive (goroutines, tasks, actors…) -->
- <!-- Shared-state discipline -->
- <!-- Cancellation and timeout handling -->

## Environments And Toolchain

- <!-- Package manager / module system -->
- <!-- Version pinning and lock files -->
- <!-- Linter / formatter (and whether to enforce here) -->
- <!-- Build / run command convention -->

## Testing Expectations

- <!-- Test framework to use -->
- <!-- What to cover: public API, edge cases, failure paths -->
- <!-- Isolation rule (no shared mutable state between tests) -->
- <!-- Integration vs. unit distinction -->

## Review Checklist

- Check <!-- language-version compatibility issue -->.
- Check <!-- common subtle bug in this language -->.
- Check <!-- resource / memory / goroutine leak surface -->.
- Check <!-- error-handling completeness -->.
- Check <!-- test coverage of changed behaviour -->.

## References

- Official docs / spec: `references/official-<tech>-guidance.md`
  <!-- Populate this file with source cards from deep-research; it becomes a
       knowledge-graph node and is queryable via graph_query.py. -->
```

---

## Section guidance

| Section | Rule |
|---|---|
| `description` frontmatter | Single sentence, starts with "Apply this skill when…". Passive trigger, not a command. |
| Default Approach | Always 3 bullets: read first, simplest design, readability > perf. Adapt wording only. |
| Language / API Choices | 5–8 bullets max. Only concrete, actionable choices the agent can check mechanically. |
| Module / Design Patterns | Structural rules, not opinion. Link to known patterns by name. |
| Error Handling | Cover: how to create, propagate, log, clean up. |
| Concurrency | If the tech has no concurrency model, collapse into a one-liner or omit. |
| Toolchain | Version management + build command. No CI/CD (that's `git-workflow`). |
| Testing | Framework + coverage target + isolation rule. Keep under 6 bullets. |
| Review Checklist | 5–8 checkable items. Must be mechanically verifiable, not "make sure it's good". |
| References | Always point to a `references/` file that accumulates source cards from `deep-research`. |

## File layout for new skill

```
skills/<name>/
  SKILL.md                              ← this template filled out
  references/official-<tech>-guidance.md  ← source cards from deep-research
  agents/openai.yaml                    ← optional: OpenAI-compatible agent spec
  scripts/                              ← optional: helper scripts (linters, formatters)
```
