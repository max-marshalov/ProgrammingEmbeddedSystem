# Context

## Objective

Establish, by experiment rather than by reading, what the ITMO CLAB
loading service requires of an image — then land that knowledge in this
repository in the form the repository's own conventions prescribe.

The compiler runtime cannot be written without this: the image format,
the trace buffer map, the checksum and the condition for the service to
show a result at all are all undocumented outside the vendor SDK.

## What the work was

A bare-metal C project, `experiments/clab-probe`, built with the same
pipeline the compiler output will use (`clang` → `ld.lld` →
`llvm-objcopy`), with no HAL, no libc and no CubeIDE. Eight probes, each
testing one question, each uploaded to the stand about once. A QEMU
harness decoded the CCM buffers first, so only questions QEMU could not
answer were spent as uploads.

The whole experiment ran in a separate working copy outside this
repository. This session transferred the result in.

## Repo facts

- `docs/` is human-authored. The agent does not write to it — not edits,
  not additions. Cited read-only.
- `docs/vendor/SDK_cLAB` is a submodule under GPL-3.0 at `430df58`.
  Third-party source: read it, cite it by path, never patch it.
- Three link profiles are required: `flash`, `clab`, `qemu` (R21).
- `docs/toolchain.md` names the exact tools the build uses: `clang`,
  `ld.lld`, `llvm-objcopy`, `llvm-dwarfdump`, `qemu-system-arm` on
  `netduinoplus2`. The Makefile matches it without adjustment.
- The language is `luch`, files end in `.luch` (`docs/language_spec.md:5`).
- Generated layer, per `AGENTS.md`: `specs/`, `adrs/`, `agent-memory/`,
  `research/`, `knowledge-base/`, `prompts/`, `tasks/` + `TASKS.md`.
- `adrs/`, `knowledge-base/`, `tasks/` and `TASKS.md` had never been
  created before this session.
- Branch `feature/first-steps`, HEAD `85a080f`, clean tree.

## Constraints

- The stand is reachable only through a web interface. One upload yields
  one bit of information, so the budget of uploads is the scarcest
  resource in the whole experiment, and the QEMU-first discipline exists
  to protect it.
- The runtime must not need HAL, libc or CubeIDE. Verified, not assumed.
- Comments in code and documentation in Russian (N2).
- No new runtime dependency.

## Active decisions

Recorded as ADRs rather than in prose, so each can be revisited alone:

- ADR-0001 — freestanding runtime, no HAL, no libc.
- ADR-0002 — the loader supplies the clock; the runtime configures none.
- ADR-0003 — terminate the trace on every path, fault handlers included.

## Paths

- Probe and its build: `experiments/clab-probe/`
- Verification log: `experiments/clab-probe/HYPOTHESES.md`
- Spec: `specs/2026-10-12-clab-contract.md`
- Facts: `knowledge-base/itmo-clab-contract.md`

## Related

Spec: R-RUNTIME-1
Related: [[2026-10-07-prune-skills]] (the pass that established which
parts of the generated layer were still unbuilt)