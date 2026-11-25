---
name: deep-research
description: Evidence-backed investigation and recommendations. Use for broad technical research, external docs, source comparisons, root-cause analysis, standards, or hardware claims. Always check the local knowledge library first; store every significant finding so knowledge accumulates across sessions.
compatibility: Requires Python 3.11+ and network access for web search; local knowledge base works offline
license: Apache-2.0
metadata:
  kind: process
---

# Deep Research

Use when an answer must be grounded in collected evidence.

## Workflow

### Step 0 — Local-first check (mandatory)
Before any web search, check whether prior sessions already answered this:
```bash
python skills/deep-research/scripts/deep_research.py local-first "question"
# or directly in the graph:
python maintenance/knowledge-graph/scripts/graph_query.py seed "keywords" --type knowledge
python maintenance/knowledge-graph/scripts/graph_query.py related "keywords" --hops 2
```
- Exit 0 (score ≥ threshold): local knowledge is sufficient — skip or minimise web search.
- Exit 1: no/partial local knowledge — proceed with steps below, then store findings.

### Step 1 — Plan
```bash
python skills/deep-research/scripts/deep_research.py plan "question"
```

### Step 2 — Search
```bash
python skills/deep-research/scripts/deep_research.py search "question" --preset general
```

### Step 3 — Cross-check critical claims
Verify hardware, protocol, clock, descriptor, memory, or safety claims with a second source.

### Step 4 — Separate: confirmed facts, assumptions, unknowns.

### Step 5 — Store findings (mandatory after every non-trivial research session)
```bash
# store one finding + its source
python skills/deep-research/scripts/deep_research.py store-findings \
  --topic "Topic Title" \
  --finding "Confirmed: USB SOF requires exactly 48 MHz for full-speed." \
  --source "https://www.st.com/.../um0424.pdf" --source-title "UM0424 USB Core" \
  --trust T1 --used-for "clock configuration"

# or use the library script directly for bulk input
python skills/deep-research/scripts/knowledge_library.py store --topic "..." ...
```
This feeds `knowledge-base/<topic>/` which the `knowledge-graph` indexes automatically.

## Scope

This skill is the everyday tier: local knowledge base first, a handful of source
cards, an answer. It is the **single** research path in this bundle - there is no
vendored escalation pipeline (see `skills/VENDOR.md`; R-SKILLS-4 removed it,
because 19 surfaces consumed 49% of the preloaded routing budget while never
running here).

A user who asks for `hyperresearch` by name is asking for something this repo no
longer ships. Say so once, offer this skill plus the optional
`agents-workflow/optional/document-intelligence/` over `docs/vendor/`, and
proceed with those rather than blocking on a vendoring decision.

`deep-research` is sufficient for every requirement in `docs/requirements.md`:
protocol and register evidence comes from the datasheets and RM0090 in
`docs/vendor/`, which the optional `document-intelligence` skill reads directly.

## Handling Conflicting Sources

Never average conflicting sources into a vague claim. Resolve or report:

1. Rank by trust tier first (T1 beats T4 regardless of how confident the T4 text sounds).
2. Within a tier, prefer the more specific, more recent, and more directly
   observed source; a vendor's own erratum beats its own datasheet body.
3. If two T1/T2 sources genuinely disagree, record **both** positions as a single
   finding with the disagreement stated explicitly, and say which one the
   recommendation assumes and what would falsify it.
4. State the resolution rule you used in the finding - a later session must be
   able to re-open the decision without redoing the search.

## Source trust
| Tier | Examples |
|---|---|
| T1 ★★★ | Official/vendor docs, RFCs, IEEE standards |
| T2 ★★☆ | Upstream source, release notes, maintainer comments |
| T3 ★☆☆ | Package registries, structured Q&A |
| T4 ☆☆☆ | Broad web, blog posts |

## Commands reference
```bash
deep_research.py local-first "query"                  # check local KB first
deep_research.py plan "question"                       # suggest sources
deep_research.py search "question" --preset general    # web search
deep_research.py store-findings --topic "..." ...      # save to KB
deep_research.py decision-template "question"          # decision memo scaffold
deep_research.py probe-llms <domain>                   # check llms.txt
knowledge_library.py local-search "query"              # KB keyword search
knowledge_library.py list                              # list all topics
knowledge_library.py show <slug>                       # show topic findings
knowledge_library.py rebuild-index [--check]            # regenerate or verify knowledge-base/INDEX.md
```

## Knowledge library layout
```
knowledge-base/
  <card>.md         – one verified subject, flat card
  <topic-slug>/
    findings.md     – bullet findings with dates and source refs
    sources.md      – source-card table (title / URL / trust / used-for)
    meta.json       – title, created, updated, tags, counts
  README.md         – tracked policy
  INDEX.md          – local generated view of cards and topics
```

## References
- Source presets and trust policy: `skills/deep-research/references/sources.md`.
- Script docs: `skills/deep-research/scripts/README.md`.

## Guardrails
- **Never skip the local-first check.** Web search is expensive and results are transient.
- Store compact source cards, not long pastes. Target ≤ 7 findings per session.
- Prefer T1/T2 sources before T3/T4. Do not recommend without a supporting source.
- For STM32 USB/clock claims, verify the `48 MHz` USB path with a T1 source.
- Knowledge entries become graph nodes — use descriptive topic titles so `related` surfaces them.
