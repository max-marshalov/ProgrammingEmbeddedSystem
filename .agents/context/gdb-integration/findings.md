# Findings

## 2026-10-29 — Repository status

Main has no found Kotlin/ANTLR/LLVM compiler sources. Seven second-steps sources plus the user document are snapshotted with hashes in `research/inputs/gdb/`. Implementation needs G0 readiness.

## 2026-10-29 — Coordinates and language support

ANTLR indices may be code points, Kotlin String uses UTF-16, spans use UTF-8 bytes: explicit conversion required. DWARF does not add a Luch expression parser to GDB. Sources: `research/notes/gdb-integration-review-2026-10-29.md`; application: R-DEBUG-1.
