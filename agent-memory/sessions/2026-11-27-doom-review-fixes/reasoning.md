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
- Initialize `GMutex` in plugin install instead of using `G_MUTEX_INIT`; installed
  GLib 2.82 no longer exposes that initializer macro.
- Bound short stream work with route_index==1 and a 20M instruction ceiling;
  startup alone executes about 7.5M instructions, so a 1M ceiling was invalid.
- Re-run render/16/256 workloads after tooling changes; every counter, frame
  hash and stream diagnostic matches the accepted flat-span reports.
- Catch `TimeoutExpired` separately so callers receive the command and timeout
  context instead of a raw subprocess exception.
- Probe `pkg-config --exists glib-2.0` before building the plugin; binary
  presence alone does not prove the development package is installed.
