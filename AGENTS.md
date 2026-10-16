# Project agent instructions

Read [agents-workflow/AGENTS.md](agents-workflow/AGENTS.md) before working in this
project. The installed skill catalog is
[agents-workflow/skills/ROUTER.md](agents-workflow/skills/ROUTER.md).

Skill paths in the bundle are relative to `agents-workflow/`; run its Python
helpers from that directory. Project memory, specs and research belong at the
project root. Vendor submodules are registered in the root `.gitmodules`.

## Directory ownership (non-negotiable)

- **`docs/` is human-authored input. The agent MUST NOT write to it** - no edits,
  no reformatting, no additions, no deletions, no "cleanup". Read it and cite it
  by file; a section or clause number may be cited only for a document marked
  stable. `language_spec.md`, `stdlib_spec.md` and `requirements.md` are not yet
  stable, so cite them as a whole. If a document looks wrong, say so in the
  response or in `specs/`, and leave the file untouched. It is the primary source:
  once a model writes into it, nobody can tell the original from a hallucination.
- **The agent owns the generated layer and MUST create it** as the work requires
  it - do not ask the user to pre-create these, and do not skip them: `specs/`
  (`spec-workflow`), `adrs/` (`adr-audit`), `agent-memory/` (`agent-memory`),
  `research/` (`deep-research`), `knowledge-base/` (`deep-research`), `prompts/`
  (`prompt-archive`), `tasks/` + `TASKS.md` (`project-workflow`,
  `issue-workflow`).

Developer-facing guide to the same layout: [README.md](README.md).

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
python3 agents-workflow/skills/skill-forge/scripts/skill_forge.py vendor link
python3 agents-workflow/skills/skill-forge/scripts/skill_forge.py agents link
```

`agents link` makes the skills *discoverable*: it links `.claude/skills`
(Claude Code, GLM coding agents, OpenCode, OpenClaw) and `.agents/skills`
(Codex) to the bundle and creates the `CLAUDE.md` pointer. Both links are
local-only and gitignored. Verify with `skill_forge.py agents status`; the
per-host support matrix is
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

`docs/vendor/README.md` is index

`docs/vendor/SDK_cLAB` is a submodule under GPL-3.0. Third-party source: read it
as reference, cite it by path, never edit it in place.
