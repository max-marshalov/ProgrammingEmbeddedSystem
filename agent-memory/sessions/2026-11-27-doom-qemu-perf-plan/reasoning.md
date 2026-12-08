# Reasoning

## Chosen approach

TCG execution callbacks provide exact dynamic guest instruction counts, and
memory callbacks provide load/store counts. They are reproducible proxies for
relative CPU work on a fixed binary and workload.

## Rejected as primary evidence

- QEMU wall time: host load and translator overhead dominate.
- `-icount`: deterministic virtual time, not cycle-accurate emulation.
- Host `test_perf.sh`: useful for algorithm triage, but x86 timing is not ARM.
- Renode/custom SSD1306 model: separate platform project; not needed to profile
  the CPU renderer now.

## Risks and controls

- Plugin overhead: aggregate counters first; symbol histograms only on short runs.
- Instruction reduction may not reduce F427 cycles: final claim stays relative.
- `probe_walk` misses renderer cost: use `probe_stream` for performance coverage.
- Exact output can regress through rounding/live-sector changes: retain oracle,
  door golden frame and byte-level frame comparisons.

## Implemented choices

- Plugin schema `tcg-perf-v1` emits executed instructions/blocks, loads/stores
  and top-32 hot translated blocks; deterministic symbol attribution comes from
  the matching ELF.
- Profiling identified `fill_column`; live floor/ceiling/light reads remain in the
  loop, while invariant light/tone and Z-depth moved outside it.
- Wall/sprite optimizations were deferred because the measured top cost was flat
  columns and exact output was preserved without broad changes.
