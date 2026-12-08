# Flat-span implementation result

- Status: accepted; `tasks/T-20261127-doom-flat-span.md` is `done`.
- Added identical `plot_page(x, page, set_bits, clear_bits)` to QEMU/flash platforms.
- `fill_column` batches flat/sky spans by framebuffer page; ZBUF updates stay in the row loop.
- Guest instructions: cameras −6.43…−7.86%, 16 frames −6.26%, 256 frames −5.81%.
- Loads/stores fell on every measured workload.
- Exact frames/state and full 3336-frame raw route unchanged; SHA-256 `ce3321c80860c4a5c3c2719e024512779f917a5f2027338965aa481509caae98`.
- Firmware 74,976 B (+192), assets 436,014 B, data+bss 33,508 B, combined 698,158 B.
- Combined SHA-256 `338e85e21a27a121184f6fc0ca9ad1fbef4e17eef6fe453803fabc6add38bd44`; sidecar verifies.
- Focused exact, walkthrough, size, flash-build, flash-image and profiler self-test gates pass.
- No board FPS claim; board acceptance remains separate.
