# Step8 runtime gaps — resumed 2026-11-10

Read exactly3 new primary artifacts, within cap3: local RM0090 Rev17 PDF; GDB §E.5 qCRC manual; pinned upstream remote.c. [Batch manifest](batch-gap-runtime.json) records exact URLs, versions and failed variants. Existing GDB Memory page was re-opened, not counted as new. No new tooling/dependencies installed; docs/ untouched. Cards/claims are ready for sync and stable citation indexing.

## CG-03 — documentary gap closed; board execution open

Applied document-intelligence to read-only LFS PDF `.git/lfs/objects/6b/0e/6b0e1d3bd9dfd0af230f65195652909dda687d784facae3f5f3d592e2c130495`:21928652 bytes,1747pages, SHA256 matches filename. Header and metadata identify RM0090 Rev17 June2018. pypdf gives readable text; inspected rendered pp69/290 to verify table fields. §2.4 pp69–70 establishes BOOT pins and initial vector/stack fetch from boot alias0; §9.2.1 pp289–290 is specifically for F405/407/415/417 and establishes software MEM_MODE remapping. Online ST link might serve a later revision; no assertion it is byte-identical.

This strengthens the position that RAM launch needs a board-specific startup contract. It does not determine actual BOOT wiring, current MEMRMP/VTOR, cLab loader behavior or correct register writes for the absent runner. These remain G0/D01/D16/D17 empirical gates. No arbitrary fixed memory address or universal reset recipe was introduced.

## CG-04 — comparison assurance narrowed; actual path still open

Re-opened existing [Memory manual](https://sourceware.org/gdb/current/onlinedocs/gdb.html/Memory.html): compare-sections supports readonly loadable selection and can accelerate via qCRC. New [§E.5](https://sourceware.org/gdb/current/onlinedocs/gdb.html/General-Query-Packets.html) specifies range CRC32. New pinned [remote.c](https://gnu.googlesource.com/binutils-gdb/+/d01e823438c7dc264d6885fbbfeace4d8955dcb7/gdb/remote.c), functions remote_target::verify_memory / compare_sections_command, confirms CRC or fallback and **LMA** selection. This overturns loose wording that every compare-sections match is a full target-byte readback, and limits executable-identity claims when VMA differs from LMA.

Proposed evidence record: GDB/server versions; selected sections and actual nonempty address/length ranges; LMA/VMA relation; method `crc32` or independently verified `byte-readback` or `unknown`; target halted state and verification phase before software breakpoint insertion. CRC32 match is useful mismatch detection, not cryptographic attestation. A generic memory API response is not proof that physical target reads occurred: byte-readback mode additionally needs capability/wire evidence and an explicit policy for debugger/server caches, trusted readonly-memory reads and breakpoint shadowing. None of those server-specific paths was executed here; do not claim cache bypass by merely naming compare-sections.

Actual remote packets, controlled mutation rejection, mapping changes and before/after breakpoint behavior remain D17 integration tests. The source snapshot is a pinned implementation example, not a version assertion about installed GDB17.2. Native GDB cannot test ARM here. No board/QEMU/remote session ran and no D-ID became PASS.
