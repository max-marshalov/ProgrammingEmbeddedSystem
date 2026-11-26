# Reasoning

## Why this candidate

After hoisting flat lighting, the remaining measured hotspot is still
`fill_column`. Its hot blocks account for about 28.32M of 58.39M instructions on
the 16-frame gameplay workload. Each rendered pixel currently performs a
volatile framebuffer read-modify-write through `platform.plot`. A page mask can
replace up to eight such RMW operations with one while preserving the 1-bit
buffer layout.

## Design choices

- Use page-byte masks rather than changing framebuffer resolution or renderer
  style.
- Keep `plot_page` semantics identical on QEMU and flash platforms.
- Preserve false-pixel clearing through `clear_bits`; simply skipping false
  pixels would change overdraw behavior.
- Keep ZBUF row-major. Vertical spans are strided there, so the optimization does
  not falsely assume contiguous ZBUF writes.
- Do not combine this change with front-to-back traversal, wall spans, sprites,
  HUD batching or board I2C work. Those require separate measurements and review.

## Rejected as next steps

- Front-to-back BSP traversal has higher visual/state risk and needs an occlusion
  invariant before implementation.
- Sprite column parsing is not yet a top measured path.
- Wall span work is promising but belongs to a separate exact-output change.
- ZBUF epoch/layout changes alter a shared renderer contract.
- I2C DMA/double buffering cannot be validated without the board.

## Failure modes

- Incorrect masks leave stale pixels or erase valid pixels.
- Partial page groups write outside the viewport.
- ZBUF and framebuffer diverge, changing later wall/sprite occlusion.
- Instruction reduction does not translate to F427 cycle reduction.
- Code growth consumes budget without enough measured benefit.

Exact frame/state oracles, full raw-route equality and resource gates are the
primary defenses. If the measured benefit is absent, do not accept the change.
