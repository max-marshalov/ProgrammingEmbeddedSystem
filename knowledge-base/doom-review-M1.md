# M1 asset converter review

- Date: 2026-11-25
- Stage: M1 (asset converter and container)
- Reviewer: `M1AssetReview` (reviewer agent)
- Requested model: `muse-spark-1.3-contributor`
- Actual model reported by harness: `opencode-go/deepseek-v4.1-flash` (requested model was not available; recorded as a process deviation)
- Initial verdict: **FAIL**
- Scope: `examples/doom/tools/{wad,map,textures,build}.py`, generated `doom_assets.bin`/manifest, tests, docs.

## Verified independently

- `python3 -m unittest discover -s examples/doom/tests -v` → 14/14 OK.
- Rebuild to `/tmp/rebuild.bin` → 397150 bytes, SHA-256 `366061a57f02d530c5a920eec6a1aa0c949ff1b86098d843faac329222ecdfd2`, byte-identical to the committed image; manifest reproducible.
- Container: magic `DLCH`, version 1, 64-byte header, counts 2/65/34/389, all table/blob offsets 4-aligned and in bounds, total size correct, blobs non-overlapping.
- Map arrays (things/linedefs/vertexes/segs/ssectors/nodes/blockmap) byte-identical to the WAD; all sidedefs verified with the correct 12-byte stride; sector heights/flats/light matched before the sector-offset fix.
- Budget: 397150 ≤ 443386; asset window ends before `0x080C0000`.

## Findings and resolution

1. **BLOCKER: Doom post parser skipped the trailing pad byte.**
   `textures.py` advanced by `length` after reading post pixels; a post is
   `[topdelta][length][pad][pixels][pad]`. 60/65 textures, 374/389 sprites and
   the sky were built from corrupt pixels (e.g. `TROOA1` column 0 parsed as 15
   posts instead of one).
   **Fixed:** `cursor += length + 1`; regression test `test_picture_post_pad`.

2. **BLOCKER: sector light/special/tag read from the wrong offsets.**
   `map.py` used bytes 20/21/22; the SECTORS record is `light u16 @20`,
   `special u16 @22`, `tag u16 @24`. All tags/specials were shifted.
   **Fixed:** `struct.unpack_from("<HHH", sectors_raw, offset + 20)`; container
   packs `<hhHHBBH>` (tag u16, so E1M2 tag 999 fits); regression assertions in
   `test_specials`.

3. **MAJOR: transparent wall textures were flattened to opaque black.**
   `BRNBIGC`/`BRNBIGL`/`BRNBIGR` have uncovered pixels in the middle slot.
   **Fixed:** `compose_texture` keeps `None` for uncovered pixels; `OneBitTexture`
   carries an optional 1-bit coverage mask; the container appends the mask after
   the color plane and sets texture flag bit 0. `asset.luch` exposes
   `texture_has_mask`, `texture_mask_byte`, `texture_opaque`.

4. **MAJOR: sprite allowlist omitted gameplay lumps.**
   118 six-character gameplay prefixes were missing (`BAL1`, `MISL`, `PUFF`,
   `BLUD`, `APLS`, `TFOG`, muzzle flashes, etc.).
   **Fixed:** 23 missing prefixes added to `SPRITE_PREFIXES`; sprite count rose
   from 389 to 483; manifest records all names. UI/music prefixes remain excluded.

5. **MINOR: no thing classification/unknown-type guard.**
   **Fixed:** `KNOWN_THINGS` set, conversion error on unknown types,
   manifest `thing_types`/`decorations`/`unsupported`; current `unsupported` is
   empty.

6. **MINOR: documentation recorded ammo boxes as keys and repeated the sector
   misparse.**
   **Fixed:** only key is type 13 (red keycard) in E1M2; `2046/2048/2049` are
   ammo boxes; true E1M1 tags `1,2`, specials `1,7,8,9,12`; E1M2 tags
   `1,4,5,6,7,8,10,11,12,13,999`, specials `1,2,3,7,8,9,12,13`.

## Rebuild after fixes

- `doom_assets.bin`: **436014 bytes** (65 textures, 34 flats, 483 sprites),
  margin 7372 bytes under the 443386-byte budget.
- Masks: `BRNBIGC` 2048 B, `BRNBIGL` 512 B, `BRNBIGR` 512 B, `SKY1` 4096 B.
  `SKY1` is fully opaque; its mask is currently reserved but not required.
- Tests: `python3 -m unittest discover -s examples/doom/tests -v`
  → 16/16 OK; M2 `test_assets_qemu.sh` and `test_runtime.sh` pass.

## Open after this review

- Re-review the fixes independently.
- M2 runtime consumes only counts/offsets; mask accessors need coverage in the
  renderer tests.
- The requested reviewer model was unavailable; exact-model compliance remains
  a process deviation. No push was made.
