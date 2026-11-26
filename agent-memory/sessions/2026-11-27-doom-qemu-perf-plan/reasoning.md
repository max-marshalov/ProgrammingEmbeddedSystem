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

## Open implementation choices

Select exact plugin output format and symbol attribution after the profiler spike;
these choices do not change the task acceptance criteria.
