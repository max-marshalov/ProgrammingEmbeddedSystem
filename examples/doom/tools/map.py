"""Doom map parsing and validation for E1M1/E1M2."""

from __future__ import annotations

from dataclasses import dataclass
import struct

from wad import Wad, WadError


@dataclass(frozen=True)
class Thing:
    x: int
    y: int
    angle: int
    kind: int
    flags: int


@dataclass(frozen=True)
class Vertex:
    x: int
    y: int


@dataclass(frozen=True)
class Sector:
    floor_height: int
    ceiling_height: int
    floor_flat: str
    ceiling_flat: str
    light: int
    special: int
    tag: int


@dataclass(frozen=True)
class Sidedef:
    x_offset: int
    y_offset: int
    top: str
    bottom: str
    middle: str
    sector: int


@dataclass(frozen=True)
class Linedef:
    v1: int
    v2: int
    flags: int
    special: int
    tag: int
    right: int
    left: int


@dataclass(frozen=True)
class Seg:
    v1: int
    v2: int
    angle: int
    linedef: int
    side: int
    offset: int


@dataclass(frozen=True)
class SubSector:
    count: int
    first: int


@dataclass(frozen=True)
class Node:
    x: int
    y: int
    dx: int
    dy: int
    bbox: tuple[int, int, int, int, int, int, int, int]
    children: tuple[int, int]


@dataclass(frozen=True)
class MapData:
    name: str
    things: tuple[Thing, ...]
    vertexes: tuple[Vertex, ...]
    sectors: tuple[Sector, ...]
    sidedefs: tuple[Sidedef, ...]
    linedefs: tuple[Linedef, ...]
    segs: tuple[Seg, ...]
    subsectors: tuple[SubSector, ...]
    nodes: tuple[Node, ...]
    blockmap: bytes

    def validate(self) -> None:
        vcount = len(self.vertexes)
        scount = len(self.sectors)
        sdcount = len(self.sidedefs)
        lcount = len(self.linedefs)
        segcount = len(self.segs)
        sscount = len(self.subsectors)
        ncount = len(self.nodes)
        if not self.things:
            raise WadError(f"{self.name}: no things")
        for i, line in enumerate(self.linedefs):
            if line.v1 >= vcount or line.v2 >= vcount:
                raise WadError(f"{self.name}: linedef {i} has a bad vertex")
            if line.right >= sdcount and line.right != 0xFFFF:
                raise WadError(f"{self.name}: linedef {i} has a bad right sidedef")
            if line.left >= sdcount and line.left != 0xFFFF:
                raise WadError(f"{self.name}: linedef {i} has a bad left sidedef")
        for i, sector in enumerate(self.sectors):
            if sector.light > 255 or sector.special > 255:
                raise WadError(f"{self.name}: sector {i} has out-of-range light/special")
        for i, side in enumerate(self.sidedefs):
            if side.sector >= scount:
                raise WadError(f"{self.name}: sidedef {i} has a bad sector")
        for i, seg in enumerate(self.segs):
            if seg.v1 >= vcount or seg.v2 >= vcount:
                raise WadError(f"{self.name}: seg {i} has a bad vertex")
            if seg.linedef >= lcount:
                raise WadError(f"{self.name}: seg {i} has a bad linedef")
            if seg.side > 1:
                raise WadError(f"{self.name}: seg {i} has side {seg.side}")
            line = self.linedefs[seg.linedef]
            if seg.side == 0 and line.right == 0xFFFF:
                raise WadError(f"{self.name}: seg {i} uses missing right sidedef")
            if seg.side == 1 and line.left == 0xFFFF:
                raise WadError(f"{self.name}: seg {i} uses missing left sidedef")
        if not self.subsectors:
            raise WadError(f"{self.name}: no subsectors")
        first_seg = 0
        for i, sub in enumerate(self.subsectors):
            if sub.first != first_seg:
                raise WadError(f"{self.name}: subsector {i} does not start at {first_seg}")
            if sub.first + sub.count > segcount:
                raise WadError(f"{self.name}: subsector {i} exceeds SEGS")
            first_seg += sub.count
        if first_seg != segcount:
            raise WadError(f"{self.name}: subsectors cover {first_seg} of {segcount} segs")
        for i, node in enumerate(self.nodes):
            for child in node.children:
                if child & 0x8000:
                    if (child & 0x7FFF) >= sscount:
                        raise WadError(f"{self.name}: node {i} has a bad subsector child")
                elif child >= ncount:
                    raise WadError(f"{self.name}: node {i} has a bad node child")
        if len(self.blockmap) < 8:
            raise WadError(f"{self.name}: blockmap is truncated")


def _records(raw: bytes, size: int, lump: str) -> range:
    if len(raw) % size:
        raise WadError(f"{lump}: size {len(raw)} is not a multiple of {size}")
    return range(0, len(raw), size)


def _read_strings(data: bytes, offset: int) -> str:
    return data[offset : offset + 8].split(b"\0", 1)[0].decode("ascii", "replace").upper()


def parse_map(wad: Wad, name: str) -> MapData:
    lumps = wad.map_lumps(name)
    things_raw = lumps["THINGS"]
    lines_raw = lumps["LINEDEFS"]
    sides_raw = lumps["SIDEDEFS"]
    verts_raw = lumps["VERTEXES"]
    segs_raw = lumps["SEGS"]
    subs_raw = lumps["SSECTORS"]
    nodes_raw = lumps["NODES"]
    sectors_raw = lumps["SECTORS"]

    things = tuple(
        Thing(*struct.unpack_from("<hhHHH", things_raw, offset))
        for offset in _records(things_raw, 10, "THINGS")
    )
    vertexes = tuple(
        Vertex(*struct.unpack_from("<hh", verts_raw, offset))
        for offset in _records(verts_raw, 4, "VERTEXES")
    )
    sectors = tuple(
        Sector(
            struct.unpack_from("<h", sectors_raw, offset)[0],
            struct.unpack_from("<h", sectors_raw, offset + 2)[0],
            _read_strings(sectors_raw, offset + 4),
            _read_strings(sectors_raw, offset + 12),
            *struct.unpack_from("<HHH", sectors_raw, offset + 20),
        )
        for offset in _records(sectors_raw, 26, "SECTORS")
    )
    sidedefs = tuple(
        Sidedef(
            struct.unpack_from("<h", sides_raw, offset)[0],
            struct.unpack_from("<h", sides_raw, offset + 2)[0],
            _read_strings(sides_raw, offset + 4),
            _read_strings(sides_raw, offset + 12),
            _read_strings(sides_raw, offset + 20),
            struct.unpack_from("<H", sides_raw, offset + 28)[0],
        )
        for offset in _records(sides_raw, 30, "SIDEDEFS")
    )
    linedefs = tuple(
        Linedef(*struct.unpack_from("<HHHHHHH", lines_raw, offset))
        for offset in _records(lines_raw, 14, "LINEDEFS")
    )
    segs = tuple(
        Seg(*struct.unpack_from("<HHhHHh", segs_raw, offset))
        for offset in _records(segs_raw, 12, "SEGS")
    )
    subsectors = tuple(
        SubSector(*struct.unpack_from("<HH", subs_raw, offset))
        for offset in _records(subs_raw, 4, "SSECTORS")
    )
    nodes = tuple(
        Node(
            *struct.unpack_from("<hhhh", nodes_raw, offset),
            tuple(struct.unpack_from("<8h", nodes_raw, offset + 8)),
            tuple(struct.unpack_from("<HH", nodes_raw, offset + 24)),
        )
        for offset in _records(nodes_raw, 28, "NODES")
    )
    data = MapData(
        name=name,
        things=things,
        vertexes=vertexes,
        sectors=sectors,
        sidedefs=sidedefs,
        linedefs=linedefs,
        segs=segs,
        subsectors=subsectors,
        nodes=nodes,
        blockmap=lumps["BLOCKMAP"],
    )
    data.validate()
    return data


def special_usage(data: MapData) -> dict[str, dict[int, int]]:
    linedefs: dict[int, int] = {}
    sector_specials: dict[int, int] = {}
    sector_tags: dict[int, int] = {}
    for line in data.linedefs:
        linedefs[line.special] = linedefs.get(line.special, 0) + 1
    for sector in data.sectors:
        sector_specials[sector.special] = sector_specials.get(sector.special, 0) + 1
        sector_tags[sector.tag] = sector_tags.get(sector.tag, 0) + 1
    return {
        "linedefs": dict(sorted(linedefs.items())),
        "sector_specials": dict(sorted(sector_specials.items())),
        "sector_tags": dict(sorted(sector_tags.items())),
    }
