# Decisions

## 2026-10-29 — LLVM-based integration (R-DEBUG-1)

Use the intended LLVM path with metadata/records and O0 stack slots. Alternatives: P0 only, optimized SSA first, custom instrumentation. Revisit if G0 discovers another actual backend. No new compiler/backend dependency introduced.

## 2026-10-29 — Artifact and launch boundaries

Use same-build ELF/BIN with manifest and independent target identity check. Separate flash/RAM launch and non-programming attach. cLab is a completion/trace path, not a confirmed GDB endpoint.

## 2026-11-10 — Evidence boundaries after corpus critique

Pin applicable Arm32 debuggerCFI to ABI2025Q4 and minimal records to LLVM23.1 sources;
source reading establishes contracts, not actual binding/parser compatibility.
StrictD17 uses confirmed byte-readback, records cache/shadow/mapping policy and checks
executingVMA when different fromLMA. CRC-only remains useful reduced assurance.
Same-block initializer binding remains an explicit language decision, not emitter policy.
Historical control successes never grant a Luch D-ID PASS.
