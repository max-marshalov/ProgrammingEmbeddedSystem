"""Package Doom firmware and assets into one reproducible flash image."""

from __future__ import annotations

import argparse
import hashlib
from pathlib import Path
import struct
import sys

FIRMWARE_BASE = 0x08000000
ASSET_BASE = 0x08040000
FIRMWARE_CAPACITY = ASSET_BASE - FIRMWARE_BASE
FLASH_END = 0x08200000
ASSET_CAPACITY = FLASH_END - ASSET_BASE
ASSET_RUNTIME_LIMIT = 0x80000

MAGIC = b"DLCH"
VERSION = 1
HEADER_SIZE = 64
SKY_SIZE = 1024
UINT32_MAX = 0xFFFFFFFF

TEXTURE_ENTRY_SIZE = 16
FLAT_ENTRY_SIZE = 12
SPRITE_ENTRY_SIZE = 20
MAP_ENTRY_SIZE = 56

HEADER_STRUCT = struct.Struct("<4sHHHHHHIIIIII")


def _checked_range_end(offset: int, size: int, total: int, label: str) -> int:
    if offset < 0 or offset > UINT32_MAX:
        raise ValueError(f"{label} offset {offset} is outside the 32-bit range")
    if size < 0 or size > UINT32_MAX - offset:
        raise ValueError(f"{label} range overflows 32-bit offset arithmetic")
    end = offset + size
    if end > total:
        raise ValueError(
            f"{label} range [{offset}, {end}) exceeds asset total {total}"
        )
    return end


def validate_assets(assets: bytes) -> None:
    """Validate the DLCH header and bounds used by src/asset.luch."""
    if len(assets) < HEADER_SIZE:
        raise ValueError(
            f"assets: truncated container header: expected {HEADER_SIZE} bytes, "
            f"got {len(assets)}"
        )

    (
        magic,
        version,
        header_size,
        maps,
        textures,
        flats,
        sprites,
        sky_offset,
        texture_table,
        flat_table,
        sprite_table,
        map_table,
        total,
    ) = HEADER_STRUCT.unpack_from(assets)

    if magic != MAGIC:
        raise ValueError(f"assets: bad magic {magic!r}; expected {MAGIC!r}")
    if version != VERSION:
        raise ValueError(f"assets: unsupported version {version}; expected {VERSION}")
    if header_size != HEADER_SIZE:
        raise ValueError(
            f"assets: invalid header size {header_size}; expected {HEADER_SIZE}"
        )

    counts = (
        ("maps", maps),
        ("textures", textures),
        ("flats", flats),
        ("sprites", sprites),
    )
    for label, count in counts:
        if count == 0:
            raise ValueError(f"assets: {label} count must be nonzero")

    if total < HEADER_SIZE:
        raise ValueError(
            f"assets: total {total} is smaller than the {HEADER_SIZE}-byte header"
        )
    if total > ASSET_RUNTIME_LIMIT:
        raise ValueError(
            f"assets: total {total} exceeds runtime limit {ASSET_RUNTIME_LIMIT} bytes"
        )
    if total > ASSET_CAPACITY:
        raise ValueError(
            f"assets: total {total} exceeds flash capacity {ASSET_CAPACITY} bytes"
        )
    if len(assets) < total:
        raise ValueError(
            f"assets: truncated container: header total is {total} bytes, "
            f"file has {len(assets)}"
        )
    if len(assets) > total:
        raise ValueError(
            f"assets: trailing data: header total is {total} bytes, "
            f"file has {len(assets)}"
        )

    _checked_range_end(sky_offset, SKY_SIZE, total, "assets: sky")
    _checked_range_end(
        texture_table, textures * TEXTURE_ENTRY_SIZE, total, "assets: texture table"
    )
    _checked_range_end(flat_table, flats * FLAT_ENTRY_SIZE, total, "assets: flat table")
    _checked_range_end(
        sprite_table, sprites * SPRITE_ENTRY_SIZE, total, "assets: sprite table"
    )
    _checked_range_end(map_table, maps * MAP_ENTRY_SIZE, total, "assets: map table")


def build_flash_image(firmware: bytes, assets: bytes) -> bytes:
    """Return firmware, zero padding, and assets at their fixed flash offsets."""
    if not firmware:
        raise ValueError("firmware must not be empty")
    if len(firmware) > FIRMWARE_CAPACITY:
        raise ValueError(
            f"firmware is {len(firmware)} bytes; maximum is {FIRMWARE_CAPACITY} "
            f"bytes (0x{FIRMWARE_CAPACITY:X})"
        )
    validate_assets(assets)
    return firmware + bytes(FIRMWARE_CAPACITY - len(firmware)) + assets


def write_flash_image(firmware_path: Path, assets_path: Path, out_path: Path) -> str:
    """Write the combined BIN and its SHA-256 sidecar, returning the digest."""
    firmware_path = Path(firmware_path)
    assets_path = Path(assets_path)
    out_path = Path(out_path)
    image = build_flash_image(firmware_path.read_bytes(), assets_path.read_bytes())
    digest = hashlib.sha256(image).hexdigest()

    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_bytes(image)
    sidecar_path = out_path.with_name(f"{out_path.name}.sha256")
    sidecar_path.write_bytes(f"{digest}  {out_path.name}\n".encode("utf-8"))
    return digest


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--firmware", type=Path, required=True)
    parser.add_argument("--assets", type=Path, required=True)
    parser.add_argument("--out", type=Path, required=True, help="exact combined .bin path")
    args = parser.parse_args(argv)

    try:
        digest = write_flash_image(args.firmware, args.assets, args.out)
        image_size = args.out.stat().st_size
    except (OSError, ValueError) as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return 1

    print(f"{args.out}: {image_size} bytes, sha256={digest}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
