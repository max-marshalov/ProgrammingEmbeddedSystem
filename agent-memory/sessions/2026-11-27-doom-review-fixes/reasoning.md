# Decisions and tradeoffs

- Fix stale-report reuse by deleting `tcg.json` before every probe; do not trust
  file existence alone.
- Write the established 9-word render tape explicitly instead of relying on
  zero-filled CCM beyond EOF.
- Keep per-workload dumps separate so render reports sprite pixels and stream
  reports diagnostics without unrelated zero fields.
- Add exact SHA-256 assertions to the existing render test instead of creating a
  second render harness.
- Test small stream limits through the real profiler; retain the existing full
  walkthrough as the no-tape/default-limit gate.
- Correct evidence in committed research/tasks; label local build reports as
  reproducible artifacts rather than sources.
