# Deep Research Sources

Load this only when choosing source presets or judging trust.

## Presets
- `general`: official docs, GitHub repos/issues, broad web.
- `embedded`: ST, ARM/CMSIS, USB docs, firmware sources, community support as secondary.
- `python`: official docs, PyPI, upstream repos/issues.
- `javascript`: official docs, npm, upstream repos/issues.
- `rust`: official docs, crates.io, upstream repos/issues.
- `standards`: RFC/W3C/WHATWG/USB/spec pages.
- `research`: arXiv/OpenAlex/papers plus official project pages.

## Trust Order
1. Official/vendor docs and standards.
2. Upstream source code and release notes.
3. Maintainer issue comments.
4. Package registries.
5. Structured community Q&A.
6. Broad web summaries.

## Research Cache
- Search results may be cached under `agent-memory/.cache/research/`.
- Cache key is based on query, preset, source ids, limit, and script version.
- Use cached summaries for repeat queries, then refresh if the topic is time-sensitive.

Checklist:
- Local evidence first.
- External source only if it changes confidence.
- Record why each source is trustworthy enough.
