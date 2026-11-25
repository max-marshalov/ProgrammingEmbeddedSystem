# Project agent instructions

This file is the contract for AI agents working in this repository. Humans start
at [README.md](README.md); it is onboarding and a project map, not agent policy.
`CLAUDE.md` is a short pointer to this file for Claude Code.

Read [agents-workflow/AGENTS.md](agents-workflow/AGENTS.md) before working in this
project. The installed skill catalog is
[agents-workflow/skills/ROUTER.md](agents-workflow/skills/ROUTER.md); how to
author a skill is in
[agents-workflow/skills/AUTHORING.md](agents-workflow/skills/AUTHORING.md), and
how to vendor one is in
[agents-workflow/skills/VENDOR.md](agents-workflow/skills/VENDOR.md).

Skill paths in the bundle are relative to `agents-workflow/`; routed skills live
under `skills/`, while `maintenance/` and `optional/` are outside automatic
discovery. Run Python helpers from `agents-workflow/`. Project memory, specs and
research belong at the project root. The only Git submodule is
`docs/vendor/SDK_cLAB`, registered in the root `.gitmodules`.

## Documentation roles

- `README.md` - human onboarding, quick start and repository map. Do not turn it
  into an agent manual.
- `AGENTS.md` - this file; the project-level contract for agents.
- `CLAUDE.md` - a pointer to this file; never a second contract.
- `agents-workflow/AGENTS.md` - the bundle contract: session start, skill
  routing, task FSM and permission boundaries.
- `docs/` - human-authored source material. The directory-ownership rule below
  is non-negotiable.

## Directory ownership (non-negotiable)

- **`docs/` is human-authored input. The agent MUST NOT write to it** - no edits,
  no reformatting, no additions, no deletions, no "cleanup". Read it and cite it
  by file; a section or clause number may be cited only for a document marked
  stable. `language_spec.md`, `stdlib_spec.md` and `requirements.md` are not yet
  stable, so cite them as a whole. If a document looks wrong, say so in the
  response or in `specs/`, and leave the file untouched. It is the primary source:
  once a model writes into it, nobody can tell the original from a hallucination.
- **`examples/` holds programs built on Luch** - products such as the Tetris
  game and their own build/check scripts, not compiler examples. Compiler tests
  and tools must not depend on this tree's layout; `compiler/examples/` stays
  reserved for compiler examples.
- **The agent owns the generated layer and MUST create it** as the work requires
  it - do not ask the user to pre-create these, and do not skip them: `specs/`
  (`spec-workflow`), `adrs/` (template in
  `agents-workflow/maintenance/adr-template.md`, index command in
  `adrs/README.md`), `agent-memory/` (`agent-memory`), `research/` and
  `knowledge-base/` (`deep-research`),
  `tasks/` + `TASKS.md` (`issue-workflow` or a local task file). `prompts/` is a
  historical archive and is not extended automatically.

## Generated views are local

Indexes under `tasks/`, `adrs/`, `specs/`, `knowledge-base/`, `agent-memory/`,
and `compiler/` are local views generated from per-item source files. They are
ignored by Git and MUST NOT be edited, staged, or committed. Rebuild them with the
generator named in the section that owns the source. Authored policy pages
(`TASKS.md`, `adrs/README.md`, `specs/spec.md`, `knowledge-base/README.md`,
`agent-memory/README.md`, `prompts/README.md`, compiler `*/README.md`) remain
tracked. `prompts/` is a historical archive extended only on explicit user
request; `prompts/ROUTER.md` remains a local ignored index.

`experiments/` holds runnable experiments whose point is to answer a
question on the hardware or in the service, not to ship. Each one is
self-contained: its own build, its own tools, and a document recording
what was verified and how. `experiments/clab-probe/` is the prototype of
the compiler runtime and the measured contract of the ITMO CLAB loading
service; see [R-RUNTIME-1](specs/2026-10-12-clab-contract.md).

Initialize from the project root:

```bash
git submodule update --init --recursive
git lfs install && git lfs pull
python3 agents-workflow/maintenance/skill-forge/scripts/skill_forge.py vendor link
python3 agents-workflow/maintenance/skill-forge/scripts/skill_forge.py agents link
```

`agents link` makes the skills *discoverable*: it links `.claude/skills`
(Claude Code, GLM coding agents, OpenCode, OpenClaw) and `.agents/skills`
(Codex) to the bundle and creates the `CLAUDE.md` pointer if it is missing. The
two skill links are local-only and gitignored; `CLAUDE.md` is tracked. Verify
with `skill_forge.py agents status`; the per-host support matrix is
[agents-workflow/skills/AGENT-COMPAT.md](agents-workflow/skills/AGENT-COMPAT.md).

## `docs/vendor/` is Git LFS content

All PDFs under `docs/vendor/` are Git LFS objects (the `*.pdf` rule in the root
`.gitattributes`). The repository stores pointer stubs of about 130 bytes; the
bytes live in `.git/lfs/objects` locally and in the LFS store on the remote.

If reading a PDF returns an `oid sha256:...` line instead of content, the smudge
filter is not active for this checkout. That is **not** a corrupt document: do
not repair it and do not overwrite it - run `git lfs pull docs/vendor` and read
again.

Nothing under `docs/` gets `git add`, an overwrite, or a "fix". A pointer that
reaches the index carrying real bytes is the same ownership violation as any
other edit in `docs/`.

`docs/vendor/README.md` is the index of that directory.

`docs/vendor/SDK_cLAB` is a submodule under GPL-3.0. Third-party source: read it
as reference, cite it by path, never edit it in place.

## Before commit

- **Behavior change:** add the changelog entry to the changed spec in the same commit; regenerate `specs/INDEX.md` locally.
- **Changed skill:** from `agents-workflow/`, run
  `python3 maintenance/skill-forge/scripts/skill_forge.py validate <name>`,
  rebuild the knowledge graph with
  `python3 maintenance/knowledge-graph/scripts/graph_build.py`, and re-run the
  routing smoke tests in `skills/evals/routing-smoke.md`; record the host and
  model.
- **New PDF:** confirm it is an LFS object (`git lfs ls-files`, `git lfs fsck`)
  and that the index does not carry the real bytes.
- **Skill discovery:** from the project root, `python3
  agents-workflow/maintenance/skill-forge/scripts/skill_forge.py agents status`
  must report both skill surfaces `linked` and `CLAUDE.md` present. `BLOCKED
  (real directory)` means a local directory is shadowing a link, so skill
  routing is not trustworthy.

## Pull requests and issues

Every issue or pull request created or materially updated by an agent must state
the model(s) used in its body. Use the exact identifier exposed by the runtime,
including the provider prefix when present - never a generic family name.

- One model: `Model: <exact model id>` - for example,
  `Model: <provider>/<model-id>`
- Several models: `Models: <id-1>, <id-2>` - for example,
  `Models: <provider>/<model-id>, <provider>/<model-id>`

Put the line at the end of the body. When another agent materially edits the
body, append its identifier to the existing `Models:` line instead of replacing
earlier entries; do not list the same model twice. An agent that materially
contributes but cannot edit the body (for example, a reviewer) puts the same line
in its review or comment. If the runtime exposes no identifier, write
`Model: unknown (<harness>)`; never guess.
