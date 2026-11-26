"""Build the immutable Doom asset image consumed by the Luch runtime."""

from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path
import struct
import sys

from wad import Wad
from map import MapData, parse_map, special_usage
from textures import (
    OneBitFlat,
    OneBitTexture,
    Sprite,
    flat_to_one_bit,
    luminance,
    pack_rows,
    parse_picture,
    picture_to_sprite,
    read_palette,
    read_patches,
    read_textures,
    sprite_lump_names,
    texture_to_one_bit,
    used_flat_names,
    used_texture_names,
)

MAGIC = b"DLCH"
VERSION = 1
HEADER_SIZE = 64
MAP_IDS = {"E1M1": 1, "E1M2": 2}
SKY_FLAT = 0xFFFE
NO_INDEX = 0xFFFF
SKY_TEXTURE = "SKY1"
BUDGET = 443_386

# Editor numbers that may appear in THINGS. Unknown numbers are a conversion
# error; decoration/corpse types are still kept and classified as decorations.
KNOWN_THINGS = {
    1, 2, 3, 4, 8, 9, 10, 11, 12, 13, 15, 24, 35, 48,
    *range(2001, 2050), 3001, 3004, 2013,
}
DECOR_THINGS = {10, 12, 15, 24}


def fnv1a(text: str) -> int:
    value = 0x811C9DC5
    for byte in text.upper().encode("ascii"):
        value ^= byte
        value = (value * 0x01000193) & 0xFFFFFFFF
    return value


def align(data: bytearray, boundary: int = 4) -> None:
    while len(data) % boundary:
        data.append(0)


def append_blob(data: bytearray, blob: bytes, boundary: int = 4) -> int:
    align(data, boundary)
    offset = len(data)
    data += blob
    return offset


def pack_things(things) -> bytes:
    return b"".join(struct.pack("<hhHHH", t.x, t.y, t.angle, t.kind, t.flags) for t in things)


def pack_linedefs(lines) -> bytes:
    return b"".join(
        struct.pack(
            "<HHHHHHH",
            line.v1,
            line.v2,
            line.flags,
            line.special,
            line.tag,
            line.right,
            line.left,
        )
        for line in lines
    )


def pack_sidedefs(sides, texture_index: dict[str, int]) -> bytes:
    out = bytearray()
    for side in sides:
        out += struct.pack(
            "<hhHHHH",
            side.x_offset,
            side.y_offset,
            texture_index.get(side.top, NO_INDEX),
            texture_index.get(side.bottom, NO_INDEX),
            texture_index.get(side.middle, NO_INDEX),
            side.sector,
        )
    return bytes(out)


def pack_vertexes(vertexes) -> bytes:
    return b"".join(struct.pack("<hh", v.x, v.y) for v in vertexes)


def pack_segs(segs) -> bytes:
    return b"".join(
        struct.pack("<HHhHHh", s.v1, s.v2, s.angle, s.linedef, s.side, s.offset)
        for s in segs
    )


def pack_subsectors(subs) -> bytes:
    return b"".join(struct.pack("<HH", s.count, s.first) for s in subs)


def pack_nodes(nodes) -> bytes:
    out = bytearray()
    for node in nodes:
        out += struct.pack("<hhhh", node.x, node.y, node.dx, node.dy)
        out += struct.pack("<8h", *node.bbox)
        out += struct.pack("<HH", *node.children)
    return bytes(out)


def pack_sectors(sectors, flat_index: dict[str, int]) -> bytes:
    out = bytearray()
    for sector in sectors:
        floor = flat_index.get(sector.floor_flat, NO_INDEX)
        ceiling = SKY_FLAT if sector.ceiling_flat == "F_SKY1" else flat_index.get(sector.ceiling_flat, NO_INDEX)
        out += struct.pack(
            "<hhHHBBH",
            sector.floor_height,
            sector.ceiling_height,
            floor,
            ceiling,
            sector.light,
            sector.special,
            sector.tag,
        )
    return bytes(out)


def downsample_sky(texture: OneBitTexture) -> bytes:
    if texture.width < 128 or texture.height < 64:
        raise ValueError("SKY1 is smaller than 128x64")
    pixels = [[0] * 128 for _ in range(64)]
    for y in range(64):
        sy = min(texture.height - 1, y * texture.height // 64)
        for x in range(128):
            sx = min(texture.width - 1, x * texture.width // 128)
            byte = texture.data[sx * ((texture.height + 7) // 8) + sy // 8]
            pixels[y][x] = (byte >> (sy % 8)) & 1
    return pack_rows(pixels, 128, 64)


def build(wad_path: Path, maps=("E1M1", "E1M2")) -> tuple[bytes, dict, dict]:
    wad = Wad.from_path(wad_path)
    palette_lum = luminance(read_palette(wad))
    textures = read_textures(wad)
    pnames = parse_pnames_safe(wad)
    patches = read_patches(wad, pnames)

    map_data = [parse_map(wad, name) for name in maps]
    allowed_line = {0, 1, 9, 11, 28, 31, 36, 46, 48, 62, 88, 103}
    allowed_sector = {0, 1, 2, 3, 7, 8, 9, 12, 13}
    for name, m in zip(maps, map_data):
        unknown_lines = sorted({l.special for l in m.linedefs} - allowed_line)
        unknown_sectors = sorted({s.special for s in m.sectors} - allowed_sector)
        if unknown_lines or unknown_sectors:
            raise ValueError(f"{name}: unknown specials lines={unknown_lines} sectors={unknown_sectors}")
    texture_names = used_texture_names([wad.map_lumps(name) for name in maps])
    texture_names.add(SKY_TEXTURE)
    flat_names = used_flat_names([wad.map_lumps(name) for name in maps])
    flat_names.discard("F_SKY1")

    missing_textures = sorted(name for name in texture_names if name not in textures)
    if missing_textures:
        raise ValueError(f"missing wall textures: {missing_textures}")

    one_bit_textures: list[OneBitTexture] = []
    for name in sorted(texture_names):
        if name not in textures:
            raise ValueError(f"texture {name!r} is not defined")
        one_bit_textures.append(texture_to_one_bit(textures[name], palette_lum, pnames, patches))
    texture_index = {texture.name: i for i, texture in enumerate(one_bit_textures)}

    one_bit_flats: list[OneBitFlat] = []
    for name in sorted(flat_names):
        try:
            one_bit_flats.append(flat_to_one_bit(name, wad.lump(name), palette_lum))
        except Exception as exc:
            raise ValueError(f"flat {name!r}: {exc}") from exc
    flat_index = {flat.name: i for i, flat in enumerate(one_bit_flats)}

    sprite_names = sprite_lump_names(wad)
    sprites: list[Sprite] = []
    for name in sprite_names:
        try:
            sprites.append(picture_to_sprite(name, parse_picture(wad.lump(name)), palette_lum))
        except Exception as exc:
            raise ValueError(f"sprite {name!r}: {exc}") from exc

    sky_texture = next((t for t in one_bit_textures if t.name == SKY_TEXTURE), None)
    if sky_texture is None:
        raise ValueError("SKY1 was not converted")

    thing_types: dict[int, int] = {}
    unsupported: list[dict] = []
    for entry in map_data:
        for thing in entry.things:
            thing_types[thing.kind] = thing_types.get(thing.kind, 0) + 1
            if thing.kind not in KNOWN_THINGS:
                unsupported.append({"map": entry.name, "type": thing.kind,
                                    "x": thing.x, "y": thing.y,
                                    "role": "unknown"})
    if unsupported:
        raise ValueError(f"unknown thing types: {unsupported}")

    data = bytearray(HEADER_SIZE)
    texture_table_offset = len(data)
    data += b"\0" * (16 * len(one_bit_textures))
    flat_table_offset = len(data)
    data += b"\0" * (12 * len(one_bit_flats))
    sprite_table_offset = len(data)
    data += b"\0" * (20 * len(sprites))
    map_table_offset = len(data)
    data += b"\0" * (56 * len(map_data))

    texture_entries = []
    for texture in one_bit_textures:
        offset = append_blob(data, texture.data)
        if texture.mask is not None:
            append_blob(data, texture.mask)
        texture_entries.append((fnv1a(texture.name), texture.width, texture.height, offset,
                                (texture.height + 7) // 8, 1 if texture.mask is not None else 0))

    flat_entries = []
    for flat in one_bit_flats:
        offset = append_blob(data, flat.data)
        flat_entries.append((fnv1a(flat.name), flat.width, flat.height, offset))

    sprite_entries = []
    for sprite in sprites:
        offset = append_blob(data, sprite.data)
        sprite_entries.append((fnv1a(sprite.name), sprite.width, sprite.height, sprite.left, sprite.top, offset, len(sprite.data)))
    for texture in one_bit_textures:
        if texture.mask is not None:
            if len(texture.mask) != len(texture.data):
                raise ValueError(f"texture {texture.name!r}: mask size mismatch")

    sky_data = downsample_sky(sky_texture)
    sky_offset = append_blob(data, sky_data)

    map_entries = []
    for entry in map_data:
        things_offset = append_blob(data, pack_things(entry.things))
        lines_offset = append_blob(data, pack_linedefs(entry.linedefs))
        sides_offset = append_blob(data, pack_sidedefs(entry.sidedefs, texture_index))
        verts_offset = append_blob(data, pack_vertexes(entry.vertexes))
        segs_offset = append_blob(data, pack_segs(entry.segs))
        subs_offset = append_blob(data, pack_subsectors(entry.subsectors))
        nodes_offset = append_blob(data, pack_nodes(entry.nodes))
        sectors_offset = append_blob(data, pack_sectors(entry.sectors, flat_index))
        blockmap_offset = append_blob(data, entry.blockmap)
        map_entries.append(
            (
                MAP_IDS[entry.name],
                len(entry.things),
                len(entry.linedefs),
                len(entry.sidedefs),
                len(entry.vertexes),
                len(entry.segs),
                len(entry.subsectors),
                len(entry.nodes),
                len(entry.sectors),
                len(entry.blockmap),
                things_offset,
                lines_offset,
                sides_offset,
                verts_offset,
                segs_offset,
                subs_offset,
                nodes_offset,
                sectors_offset,
                blockmap_offset,
            )
        )

    for i, entry in enumerate(texture_entries):
        struct.pack_into("<IHHIHH", data, texture_table_offset + i * 16, *entry)
    for i, entry in enumerate(flat_entries):
        struct.pack_into("<IHHI", data, flat_table_offset + i * 12, *entry)
    for i, entry in enumerate(sprite_entries):
        struct.pack_into("<IHHhhII", data, sprite_table_offset + i * 20, *entry)
    for i, entry in enumerate(map_entries):
        struct.pack_into("<H9H9I", data, map_table_offset + i * 56, *entry)

    total_size = len(data)
    struct.pack_into(
        "<4sHHHHHHIIIIII",
        data,
        0,
        MAGIC,
        VERSION,
        HEADER_SIZE,
        len(map_entries),
        len(texture_entries),
        len(flat_entries),
        len(sprite_entries),
        sky_offset,
        texture_table_offset,
        flat_table_offset,
        sprite_table_offset,
        map_table_offset,
        total_size,
    )

    manifest = {
        "wad": str(wad_path),
        "wad_sha256": hashlib.sha256(wad_path.read_bytes()).hexdigest(),
        "wad_size": len(wad.data),
        "version": VERSION,
        "header_size": HEADER_SIZE,
        "total_size": total_size,
        "budget": BUDGET,
        "sections": {
            "header": HEADER_SIZE,
            "texture_table": 16 * len(texture_entries),
            "flat_table": 12 * len(flat_entries),
            "sprite_table": 20 * len(sprite_entries),
            "map_table": 56 * len(map_entries),
        },
        "sky": {"offset": sky_offset, "size": len(sky_data), "width": 128, "height": 64},
        "thing_types": {str(k): v for k, v in sorted(thing_types.items())},
        "decorations": sorted(DECOR_THINGS & set(thing_types)),
        "unsupported": unsupported,
        "maps": [
            {
                "name": entry.name,
                "id": MAP_IDS[entry.name],
                "counts": {
                    "things": len(entry.things),
                    "linedefs": len(entry.linedefs),
                    "sidedefs": len(entry.sidedefs),
                    "vertexes": len(entry.vertexes),
                    "segs": len(entry.segs),
                    "ssectors": len(entry.subsectors),
                    "nodes": len(entry.nodes),
                    "sectors": len(entry.sectors),
                    "blockmap": len(entry.blockmap),
                },
                "specials": special_usage(entry),
            }
            for entry in map_data
        ],
        "textures": [
            {"name": t.name, "width": t.width, "height": t.height, "offset": offset,
             "size": len(t.data), "flags": 1 if t.mask is not None else 0,
             "mask_size": len(t.mask) if t.mask is not None else 0}
            for t, (_, _, _, offset, _, _) in zip(one_bit_textures, texture_entries)
        ],
        "flats": [
            {"name": f.name, "width": f.width, "height": f.height, "offset": offset}
            for f, (_, _, _, offset) in zip(one_bit_flats, flat_entries)
        ],
        "sprites": [
            {"name": s.name, "width": s.width, "height": s.height, "left": s.left, "top": s.top, "offset": offset, "size": size}
            for s, (_, _, _, _, _, offset, size) in zip(sprites, sprite_entries)
        ],
    }
    report = {
        "texture_bytes": sum(len(t.data) for t in one_bit_textures),
        "flat_bytes": sum(len(f.data) for f in one_bit_flats),
        "sprite_bytes": sum(len(s.data) for s in sprites),
        "map_bytes": sum(
            len(pack_things(e.things)) + len(pack_linedefs(e.linedefs)) + len(pack_sidedefs(e.sidedefs, texture_index))
            + len(pack_vertexes(e.vertexes)) + len(pack_segs(e.segs)) + len(pack_subsectors(e.subsectors))
            + len(pack_nodes(e.nodes)) + len(pack_sectors(e.sectors, flat_index)) + len(e.blockmap)
            for e in map_data
        ),
        "sky_bytes": len(sky_data),
    }
    return bytes(data), manifest, report


def parse_pnames_safe(wad: Wad) -> list[str]:
    from textures import parse_pnames

    return parse_pnames(wad)


def write_report(path: Path, manifest: dict, report: dict) -> None:
    lines = [
        "# Doom asset build report",
        "",
        f"WAD: `{manifest['wad']}`",
        f"Image: **{manifest['total_size']}** bytes / budget **{manifest['budget']}**",
        "",
        "| Section | Bytes |",
        "|---|---:|",
    ]
    for key, value in report.items():
        lines.append(f"| {key} | {value} |")
    lines += [
        "",
        "| Map | Things | Linedefs | Sidedefs | Vertexes | Segs | SSectors | Nodes | Sectors | Blockmap |",
        "|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|",
    ]
    for entry in manifest["maps"]:
        c = entry["counts"]
        lines.append(
            f"| {entry['name']} | {c['things']} | {c['linedefs']} | {c['sidedefs']} | {c['vertexes']} | "
            f"{c['segs']} | {c['ssectors']} | {c['nodes']} | {c['sectors']} | {c['blockmap']} |"
        )
    lines += [
        "",
        f"Textures: {len(manifest['textures'])}; flats: {len(manifest['flats'])}; sprites: {len(manifest['sprites'])}.",
        "",
        "Generated by `examples/doom/tools/build.py`.",
        "",
    ]
    path.write_text("\n".join(lines))


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--wad", type=Path, required=True)
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("--manifest", type=Path)
    parser.add_argument("--report", type=Path)
    parser.add_argument("--map", action="append", default=[])
    args = parser.parse_args(argv)
    maps = tuple(args.map or ("E1M1", "E1M2"))
    data, manifest, report = build(args.wad, maps)
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_bytes(data)
    if args.manifest:
        args.manifest.parent.mkdir(parents=True, exist_ok=True)
        args.manifest.write_text(json.dumps(manifest, indent=2) + "\n")
    if args.report:
        args.report.parent.mkdir(parents=True, exist_ok=True)
        write_report(args.report, manifest, report)
    print(f"{args.out}: {len(data)} bytes, textures={len(manifest['textures'])}, flats={len(manifest['flats'])}, sprites={len(manifest['sprites'])}")
    if len(data) > BUDGET:
        print(f"ERROR: image exceeds budget {BUDGET} by {len(data) - BUDGET} bytes", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
