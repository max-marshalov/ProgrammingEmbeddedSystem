# ADR-20261210-render-weapon-psprites-at-runtime: Render first-person weapon psprites at runtime

**Status**: Accepted
**Date**: 2026-12-10

## Context

The Doom port renders a 128×64 1-bit framebuffer on an STM32F427 and in QEMU.
It has no first-person weapon display yet: the world is drawn with a per-pixel
z-buffer and the HUD is a 8-row overlay. The asset container already includes
all shareware weapon frames (pistol, shotgun, chaingun, rocket launcher,
chainsaw and their muzzle flashes), but it is generated from `DOOM1.WAD` and no
WAD is available in every build environment. The asset budget has 7,372 B free
(436,014 B of 443,386 B).

Vanilla Doom draws weapon psprites after the world mask and before the status
bar, with `pspritescale = viewwidth / 320`, no depth test, and no separate
weapon sprite set. A 1-bit display cannot show the original grayscale
pre-dithered sprites directly: a faithful blit produces a translucent ghost,
and the sprites are too large for a 128×64 viewport.

## Considered Options

* **A — Runtime scaling of existing sprites, stencil + outline** — decode the
  existing posts, sample at 0.4 scale, fill the silhouette black, add a 1-pixel
  white outline; muzzle flash as a solid white silhouette.
* **B — Pre-baked half-resolution weapon frames in the asset container** — add
  hand-tuned frames at build time, no runtime scaling.
* **C — Runtime scaling, threshold/binarized blit** — sample the existing
  sprites and draw only white pixels, no stencil.
* **D — Vector/procedural weapon drawn from primitives** — no sprites.
* **E — No weapon display** — keep the HUD-only frame.

## Decision

We use option A: decode the existing sprite posts at runtime, scale by 2/5 in
both axes, fill every covered pixel black, add a 1-pixel white outline, and draw
the muzzle flash as a solid white silhouette. The weapon is clipped to the
viewport (`y < 56`), positioned from the sprite's `left`/`top` offsets using the
vanilla `psp->sx - leftoffset` / `psp->sy - topoffset` mapping anchored at the
HUD row, and animated by a small per-weapon state machine in
`examples/doom/src/weapon.luch`.

Option A keeps the asset image unchanged, so builds and tests work without a
WAD, and it preserves the existing sprite post decoder. The stencil makes the
weapon read as a solid object on a 1-bit display and the outline separates it
from dark walls. Pre-baked frames (B) would improve sampling quality but require
regenerating the asset image and shrink the remaining asset budget; runtime
sampling is cheap enough (a few thousand source-pixel iterations per frame).
Options C and D fail the readability goal; E is the status quo.

## Consequences

**Positive:**

* Weapon display works with the current asset container; no WAD or asset
  regeneration in the build path.
* The same sprite decoder is reused; only one new renderer module.
* Fixed-camera probes that do not tick the weapon stay bit-identical.

**Negative:**

* Half-resolution nearest sampling aliases 1-bit art; some frames lose detail.
* The weapon state machine and masking buffers add code and about 2 KiB of BSS.
* Timings are expressed in 15 Hz frames, not vanilla 35 Hz tics.

## Follow-up

* Measure firmware/BSS growth and guest instructions; batch page writes if the
  weapon costs more than 10% of the render workload.
* If readability is insufficient, revisit option B for selected frames.
