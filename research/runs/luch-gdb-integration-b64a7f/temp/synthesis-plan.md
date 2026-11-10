# Synthesis plan

## Core thesis

Use the existing compiler's LLVM/DWARF integration for a bounded ordinary-function O0 P0/P1.
Debugging is trustworthy only when source declaration/origin, final image/profile,
actual stopped execution context and current location/value all agree.

## Strongest beats

1. Draft A's continuous contract from immutable bytes to stopped values gives the architectural spine.
2. Draft B shows why slots, C99 tags, EHABI, flags and CRC are useful but insufficient witnesses.
3. Draft C supplies observable capability gates, session transitions and ownership-aware failure handling.
4. Exact version-pinned sources outweigh copied moving examples; executed Clang22 controls remain narrower.
5. Source semantics cannot be chosen by a debug emitter: initializer binding stays open.
6. Distinguish CRC mismatch detection from strict byte-readback, LMA from executing VMA, and host hashes from target evidence.

## Section commitments

Use the six exact H2s in prompt-decomposition.json, in order. End with ## Sources.
Open with direct recommendation and one compact paragraph of evidence status/dates.

1. Readiness: main compiler absent, proposed roles, published/installed/compatible,
   actual GDB x86/exit0 and Clang22 ARM controls. G0 precedes implementation.
2. Coordinates: cp/UTF16/UTF8 and inclusive stops, immutable bytes/EOF/CRLF,
   actual numeric control, origin/scopes, source hashes/remap. Explain once, then test implication.
3. Metadata/values: emission modes/flag order, pinned minimal records/API, no models mixing,
   conditional O0 slots, scalar size/layout/bool, DeclarationId/location/scope, semantic gate,
   C99 candidate/keyword tests, targeted structural versus semantic verification.
4. ARM stack: dated .debug_frame obligation, caller SP/LR and backend ownership,
   EHABI separation/control, final CFI/caller-values tests; ordinary calls only.
5. Artifacts/profiles: ELF/BIN pair, nonalloc/PT_LOAD/NOLOAD, Thumb/LMA/VMA,
   CRC versus strict readback/cache/shadow, RM0090 revision/pages, flash/RAM/attach server hooks,
   QEMU -S/F405/partialRCC and cLab completion/noendpoint. Separate profile table if useful.
6. Runner/acceptance: command tokens versus tokenless events, pendingAction/generation/valid stop,
   serialized actions/freshframes, argv/MI escaping, drainpipes/deadlines/ownedcleanup,
   grouped D01–D20 matrix and prioritized G0→P0→P1 plan. Link dossier05 for fuller state model.

## Tensions and decisions

Resolve, do not merely enumerate, the four source tensions in source-tensions.json.
No fabricated expert camps. Preserve source-purpose/version scopes.
Use synthesis-conflicts.md's conditional slots decision and citation hygiene.
Current #dbg_assign mismatch is a reason to probe pinned grammar, not a demonstrated LLVM23 defect.
No mandatory new JNI, dependencies, runtime personality stubs, or universal reset command recipe.

## Length and citations

Structured: pass1 about3300–3800words, final about2800–3300words, hard ceiling5000.
Pass2 shorter than pass1, original prose not concatenated draft paragraphs.
Click numbered citations using frozen source-registry.json; each factual paragraph supported.
Aim >=1.7 numbered citations/1000bodychars (target~55–65 cited bindings), never decorative citations.
## Sources must list every numbered source actually cited, with exact registry URL.
Local project/experiment links supplement primary-source citations where they actually support project facts.
Final notes links: ../gdb-integration/README.md, ../experiments/gdb/README.md,
../inputs/gdb/second-steps/docs/language_spec.md, ../../specs/2026-10-29-gdb-integration.md.
No YAML, pipeline vocabulary, rhetorical source quotations, or generic closing summary slogan.

## Draft report-backs

A:36notes,2518words, source→ELF→target→session→frame/value.
B:37notes,2530words after final tweak, useful mechanisms plus discriminating failure tests.
C:42notes,2553total/2346bodywords, practical postconditions and lifecycle gates.
All final draft files exist and were read; partial output truncation was followed by narrower reads.
