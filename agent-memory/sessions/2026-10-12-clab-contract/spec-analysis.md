# Spec analysis

What R-RUNTIME-1 was asked to do, what it deliberately did not do, and
the criteria it is accepted against.

## Requirement

Transfer the results of the CLAB contract experiment into this
repository and present them in the form its own conventions require.

## Chosen defaults

**Keep the probe as `experiments/`, do not promote it to `runtime/`.**
The Makefile builds one probe at a time and `main.c` includes a probe
header by `-D`; separating the runtime core from the test harness means
rewiring the build, and the promotion is better done once the compiler
produces its first image — at which point the runtime has a real
caller and the split is obvious. Promoting now would be naming a thing
that has not been built yet.

**Three ADRs, not one.** Independent decisions with independent
alternatives. The clock decision in particular is the one most likely
to be revisited — a `flash` profile needing its own configuration would
reopen ADR-0002 alone.

**No ADR for the build pipeline.** It follows from R20 and R21, and the
measured part belongs in the facts, not in a decision record.

**Facts and log are kept apart.** `knowledge-base/` keeps what survived
verification. `HYPOTHESES.md` keeps all fourteen hypotheses including
the ones that failed, because the failed ones are what explains the
decisions. A reader who takes the log for the facts will over-generalise;
a reader who takes the facts for the history will not know what was
tried.

**Upload budget as a design constraint.** Each stand upload yields one
bit through a web interface. The QEMU-first harness exists to spend that
budget only on what QEMU cannot model — DWT, GPIO, RCC, and the service's
own behaviour. This is why the decoder is a deliverable and not a
debugging convenience.

## Non-goals

- Writing to `docs/`. It is the human territory by rule, and no phrasing
  proposing changes there was carried into the transferred material.
- Adding a firmware skill. `ROUTER.md` records that none exists; that is
  R-SKILLS-5's business, decided after measurement.
- Transferring the prompt archive. It must be verbatim, and it cannot be
  reconstructed.
- Touching the vendor submodule.
- Closing the four open items in section 11 of the facts. Three need
  stand time; the fourth was judged not worth an upload.

## Acceptance criteria

- `experiments/clab-probe/` builds and passes its full run in this
  repository with no change after the move.
- `build/` is excluded by a local `.gitignore` and never reaches the index.
- The contract is in `knowledge-base/`, every entry carrying a source and
  how it was verified.
- Three ADRs written, indexed, cross-linked.
- The verification log transferred whole, failed hypotheses included.
- `AGENTS.md` and `README.md` name `experiments/` and say what maintains it.
- The next phase is in `tasks/` and `TASKS.md`.
- `git diff --stat` shows no file under `docs/`.

## Risks accepted

- The source working copy still exists on disk and will keep changing.
  Synchronisation is one-directional: this repository is the copy of
  record. The README of the probe says so.
- Facts are pinned to submodule revision `430df58`. A
  `submodule update --remote` invalidates them and they must be
  re-checked; the revision is stated in the card so this is visible.
- Three open items stay open. They are marked as open in the card rather
  than left to look measured.