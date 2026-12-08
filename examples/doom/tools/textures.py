"""Doom picture, texture, flat and sprite conversion to 1-bit Luch assets.

The converter keeps Doom's native pixel geometry and uses Atkinson error
diffusion on palette luminance. Wall textures carry a separate 1-bit coverage
mask when they contain transparent pixels; flats are opaque. Sprite
transparency is preserved as posts, so a 1-bit sprite does not need a mask.
"""

from __future__ import annotations

from dataclasses import dataclass
import struct
from typing import Iterable

from wad import Wad, WadError

PALETTE_LUMPS = ("PLAYPAL",)
TRANSPARENT = -1


@dataclass(frozen=True)
class Picture:
    width: int
    height: int
    left: int
    top: int
    columns: tuple[tuple[tuple[int, bytes], ...], ...]


@dataclass(frozen=True)
class TexturePatch:
    origin_x: int
    origin_y: int
    patch: int


@dataclass(frozen=True)
class TextureDef:
    name: str
    width: int
    height: int
    patches: tuple[TexturePatch, ...]


@dataclass(frozen=True)
class Sprite:
    name: str
    width: int
    height: int
    left: int
    top: int
    data: bytes


@dataclass(frozen=True)
class OneBitTexture:
    name: str
    width: int
    height: int
    data: bytes
    mask: bytes | None = None


@dataclass(frozen=True)
class OneBitFlat:
    name: str
    width: int
    height: int
    data: bytes


def read_palette(wad: Wad, index: int = 0) -> list[tuple[int, int, int]]:
    data = wad.lump(PALETTE_LUMPS[0])
    if len(data) < 256 * 3 * (index + 1):
        raise WadError("PLAYPAL is shorter than the requested palette")
    base = index * 768
    return [tuple(data[base + i * 3 : base + i * 3 + 3]) for i in range(256)]


def luminance(palette: list[tuple[int, int, int]]) -> list[int]:
    return [
        (299 * r + 587 * g + 114 * b) // 1000
        for r, g, b in palette
    ]


def parse_picture(data: bytes) -> Picture:
    if len(data) < 8:
        raise WadError("picture header is truncated")
    width, height, left, top = struct.unpack_from("<HHhh", data, 0)
    if width == 0 or height == 0:
        raise WadError("picture has zero dimensions")
    if 8 + width * 4 > len(data):
        raise WadError("picture column directory is truncated")
    columns: list[tuple[tuple[int, bytes], ...]] = []
    for x in range(width):
        offset = struct.unpack_from("<I", data, 8 + x * 4)[0]
        if offset >= len(data):
            raise WadError(f"picture column {x} offset {offset} is outside the lump")
        posts: list[tuple[int, bytes]] = []
        cursor = offset
        while True:
            if cursor >= len(data):
                break
            top_delta = data[cursor]
            if top_delta == 0xFF:
                break
            if cursor + 3 > len(data):
                break
            length = data[cursor + 1]
            cursor += 3
            if cursor + length > len(data):
                # Shareware WADs contain a few patches whose last post runs
                # past the lump; Doom clips to the lump end instead of failing.
                posts.append((top_delta, data[cursor:]))
                break
            posts.append((top_delta, data[cursor : cursor + length]))
            # Doom posts end with a pad byte after the pixel run.
            cursor += length + 1
        columns.append(tuple(posts))
    return Picture(width, height, left, top, tuple(columns))


def parse_pnames(wad: Wad) -> list[str]:
    data = wad.lump("PNAMES")
    if len(data) < 4:
        raise WadError("PNAMES is truncated")
    count = struct.unpack_from("<I", data, 0)[0]
    if 4 + count * 8 > len(data):
        raise WadError("PNAMES directory is truncated")
    names = []
    for i in range(count):
        raw = data[4 + i * 8 : 12 + i * 8].split(b"\0", 1)[0]
        names.append(raw.decode("ascii", "replace").upper())
    return names


def parse_texture_lump(data: bytes) -> list[TextureDef]:
    if len(data) < 4:
        raise WadError("TEXTURE lump is truncated")
    count = struct.unpack_from("<I", data, 0)[0]
    if 4 + count * 4 > len(data):
        raise WadError("TEXTURE directory is truncated")
    result: list[TextureDef] = []
    for i in range(count):
        offset = struct.unpack_from("<I", data, 4 + i * 4)[0]
        if offset + 22 > len(data):
            raise WadError(f"TEXTURE entry {i} is truncated")
        raw_name = data[offset : offset + 8].split(b"\0", 1)[0]
        width, height, _column_dir, patch_count = struct.unpack_from(
            "<HHIH", data, offset + 12
        )
        if width == 0 or height == 0:
            raise WadError(f"texture {raw_name!r} has zero dimensions")
        patch_start = offset + 22
        if patch_start + patch_count * 10 > len(data):
            raise WadError(f"texture {raw_name!r} patches are truncated")
        patches = []
        for j in range(patch_count):
            origin_x, origin_y, patch, _step, _colormap = struct.unpack_from(
                "<hhHHH", data, patch_start + j * 10
            )
            patches.append(TexturePatch(origin_x, origin_y, patch))
        result.append(
            TextureDef(
                raw_name.decode("ascii", "replace").upper(),
                width,
                height,
                tuple(patches),
            )
        )
    return result


def read_textures(wad: Wad) -> dict[str, TextureDef]:
    textures: dict[str, TextureDef] = {}
    for lump_name in ("TEXTURE1", "TEXTURE2"):
        try:
            data = wad.lump(lump_name)
        except WadError:
            continue
        for texture in parse_texture_lump(data):
            textures[texture.name] = texture
    return textures


def read_patches(wad: Wad, names: list[str]) -> list[Picture | None]:
    """Load patches lazily by name; absent registered-Doom patches stay None."""
    result: list[Picture | None] = []
    for name in names:
        try:
            lump = wad.lump(name)
        except WadError:
            result.append(None)
            continue
        result.append(parse_picture(lump))
    return result


def compose_texture(
    texture: TextureDef,
    pnames: list[str],
    patches: list[Picture | None],
) -> list[list[int | None]]:
    canvas: list[list[int | None]] = [[None] * texture.width for _ in range(texture.height)]
    for placement in texture.patches:
        if placement.patch >= len(pnames) or placement.patch >= len(patches):
            raise WadError(f"texture {texture.name!r} references patch {placement.patch}")
        picture = patches[placement.patch]
        if picture is None:
            raise WadError(f"texture {texture.name!r} references missing patch {placement.patch}")
        for x in range(picture.width):
            dest_x = placement.origin_x + x
            if dest_x < 0 or dest_x >= texture.width:
                continue
            for top_delta, pixels in picture.columns[x]:
                dest_y = placement.origin_y + top_delta
                for i, value in enumerate(pixels):
                    y = dest_y + i
                    if 0 <= y < texture.height:
                        canvas[y][dest_x] = value
    return canvas


def _atkinson(values: list[list[int | None]], width: int, height: int) -> list[list[int]]:
    """Return 0/1 pixels; None input pixels stay transparent (0)."""
    work = [[0.0 if v is None else float(v) for v in row] for row in values]
    opaque = [[v is not None for v in row] for row in values]
    out = [[0] * width for _ in range(height)]
    for y in range(height):
        for x in range(width):
            if not opaque[y][x]:
                continue
            old = work[y][x]
            new = 255.0 if old >= 128.0 else 0.0
            out[y][x] = 1 if new > 0 else 0
            error = (old - new) / 8.0
            for dx, dy in ((1, 0), (2, 0), (-1, 1), (0, 1), (1, 1), (0, 2)):
                nx, ny = x + dx, y + dy
                if 0 <= nx < width and 0 <= ny < height and opaque[ny][nx]:
                    value = work[ny][nx] + error
                    work[ny][nx] = 0.0 if value < 0.0 else 255.0 if value > 255.0 else value
    return out


def pack_columns(pixels: list[list[int]], width: int, height: int) -> bytes:
    out = bytearray()
    stride = (height + 7) // 8
    for x in range(width):
        column = bytearray(stride)
        for y in range(height):
            if pixels[y][x]:
                column[y // 8] |= 1 << (y % 8)
        out += column
    return bytes(out)


def pack_rows(pixels: list[list[int]], width: int, height: int) -> bytes:
    out = bytearray()
    stride = (width + 7) // 8
    for y in range(height):
        row = bytearray(stride)
        for x in range(width):
            if pixels[y][x]:
                row[x // 8] |= 1 << (x % 8)
        out += row
    return bytes(out)


def texture_to_one_bit(
    texture: TextureDef,
    palette_lum: list[int],
    pnames: list[str],
    patches: list[Picture | None],
) -> OneBitTexture:
    canvas = compose_texture(texture, pnames, patches)
    pixels = [[None if value is None else palette_lum[value] for value in row] for row in canvas]
    bits = _atkinson(pixels, texture.width, texture.height)
    opaque = [[0 if value is None else 1 for value in row] for row in canvas]
    mask = pack_columns(opaque, texture.width, texture.height) if any(None in row for row in canvas) else None
    return OneBitTexture(texture.name, texture.width, texture.height,
                         pack_columns(bits, texture.width, texture.height), mask)


def flat_to_one_bit(name: str, data: bytes, palette_lum: list[int]) -> OneBitFlat:
    if len(data) != 64 * 64:
        raise WadError(f"flat {name!r} is {len(data)} bytes, expected 4096")
    pixels = [[palette_lum[data[y * 64 + x]] for x in range(64)] for y in range(64)]
    bits = _atkinson(pixels, 64, 64)
    return OneBitFlat(name, 64, 64, pack_rows(bits, 64, 64))


def _pack_post_bits(pixels: list[int]) -> bytes:
    out = bytearray((len(pixels) + 7) // 8)
    for i, value in enumerate(pixels):
        if value:
            out[i // 8] |= 1 << (i % 8)
    return bytes(out)


def picture_to_sprite(
    name: str,
    picture: Picture,
    palette_lum: list[int],
) -> Sprite:
    canvas: list[list[int | None]] = [[None] * picture.width for _ in range(picture.height)]
    for x in range(picture.width):
        for top_delta, pixels in picture.columns[x]:
            for i, value in enumerate(pixels):
                y = top_delta + i
                if 0 <= y < picture.height:
                    canvas[y][x] = palette_lum[value]
    bits = _atkinson(canvas, picture.width, picture.height)
    out = bytearray()
    for x in range(picture.width):
        runs: list[tuple[int, list[int]]] = []
        y = 0
        while y < picture.height:
            if canvas[y][x] is None:
                y += 1
                continue
            start = y
            while y < picture.height and canvas[y][x] is not None:
                y += 1
            run = [bits[yy][x] for yy in range(start, y)]
            while len(run) > 255:
                runs.append((start, run[:255]))
                start += 255
                run = run[255:]
            runs.append((start, run))
        if len(runs) > 255:
            raise WadError(f"sprite {name!r} column {x} has too many posts")
        out.append(len(runs))
        for top, run in runs:
            out += bytes((top, len(run)))
            out += _pack_post_bits(run)
    return Sprite(name, picture.width, picture.height, picture.left, picture.top, bytes(out))


# Doom 1 sprite prefixes. The WAD has UI lumps which also look like
# "four letters + frame + rotation"; an explicit set keeps them out.
SPRITE_PREFIXES = {
    "PLAY", "TROO", "POSS", "SPOS", "SARG", "HEAD", "SKUL", "BOSS", "BOS2",
    "PAIN", "SSWV", "FATB", "BSPI", "CYBR", "KEEN", "BAR1", "BEXP",
    "PISG", "SHTG", "CHGG", "MISS", "PLSG", "BFGG", "CSAW", "PUNG",
    "SHOT", "MGUN", "LAUN", "PLAS", "BFUG",
    "CLIP", "SHEL", "ROCK", "CELL", "BPAK",
    "STIM", "MEDI", "BON1", "BON2", "SOUL", "MEGA", "ARM1", "ARM2",
    "BKEY", "RKEY", "YKEY", "BSKU", "RSKU", "YSKU",
    "PVIS", "PSTR", "PINS", "SUIT", "PMUP",
    "COLU", "CBRA", "ELEC", "LAMP", "LITE", "SMBT", "SMT2", "TLMP", "TMSL",
    "TRE1", "TRE2", "TBLU", "TGRN", "TRED", "SMIT",
    "POL1", "POL2", "POL3", "POL4", "POL5", "GOR1", "GOR2", "GOR3", "GOR4", "GOR5",
    "POB1", "POB2", "POB3", "POB4", "BLOOD", "FIRE", "CAND", "TECH",
    "BAL1", "BAL2", "BAL7", "MISL", "MISG", "MISF", "PUFF", "BLUD",
    "CHGF", "PISF", "SHTF", "SAWG", "IFOG", "TFOG", "APBX", "APLS",
    "BLIT", "BOSF", "BROK", "MANF", "PS20", "SBOX", "AMMO",
}


def sprite_lump_names(wad: Wad) -> list[str]:
    """All lumps shaped like a known Doom sprite (4 letters + frame + rotation)."""
    result = []
    for lump in wad.lumps:
        name = lump.name.upper()
        if len(name) < 6:
            continue
        if name[:4] not in SPRITE_PREFIXES:
            continue
        if not name[4].isalpha():
            continue
        if not name[5].isdigit() or name[5] == "9":
            continue
        result.append(name)
    return result


def used_texture_names(map_lumps: Iterable[dict[str, bytes]]) -> set[str]:
    names: set[str] = set()
    for lumps in map_lumps:
        sidedefs = lumps["SIDEDEFS"]
        for offset in range(0, len(sidedefs), 30):
            for slot in (4, 12, 20):
                raw = sidedefs[offset + slot : offset + slot + 8].split(b"\0", 1)[0]
                name = raw.decode("ascii", "replace").upper()
                if name and name != "-":
                    names.add(name)
    return names


def used_flat_names(map_lumps: Iterable[dict[str, bytes]]) -> set[str]:
    names: set[str] = set()
    for lumps in map_lumps:
        sectors = lumps["SECTORS"]
        for offset in range(0, len(sectors), 26):
            for slot in (4, 12):
                raw = sectors[offset + slot : offset + slot + 8].split(b"\0", 1)[0]
                name = raw.decode("ascii", "replace").upper()
                if name:
                    names.add(name)
    return names
