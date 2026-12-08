# Decisions and rejected prototypes

- Chose page-aligned set/clear masks because false pixels must clear historical framebuffer bits.
- Kept `platform.plot` for HUD and point writes; only flat/sky spans changed.
- Helper prototypes were rejected: Luch did not inline them at `-Os`, and call/spill overhead erased the store win.
- Inlined version with a separate ZBUF loop was rejected: stores stayed above baseline.
- Merging ZBUF updates into mask-building row loops shortened live ranges and reduced instructions, loads and stores.
- Current image remains unflashed; latest board measurements belong to older images.
