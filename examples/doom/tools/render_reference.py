"""Integer reference renderer for the Doom asset container.

This mirrors the Luch renderer: BSP back-to-front traversal, one-sided and
two-sided wall bands, 1-bit textures with optional coverage masks, and a
128x64 z-buffer. Flats/sky/sprites are deliberately not drawn yet; M3 adds
them after the wall path is byte-comparable.
"""

from __future__ import annotations

from dataclasses import dataclass
import json
from pathlib import Path
import struct
import sys

def tdiv(a: int, b: int) -> int:
    return a // b if a >= 0 else -((-a) // b)


def ratio16(num: int, den: int) -> int:
    n, d = num, den
    while n > 32767:
        n >>= 1
        d >>= 1
    return (n << 16) // d


def interp16(a: int, b: int, t: int) -> int:
    d = b - a
    hi = (d >> 16) * t
    mid = (((d & 0xFFFF) >> 8) * t) >> 8
    lo = ((d & 0xFF) * t) >> 16
    return a + hi + mid + lo

ROOT = Path(__file__).resolve().parents[1]
ASSET = ROOT / "assets" / "doom_assets.bin"
MANIFEST = ROOT / "assets" / "manifest.json"
FOCAL = 52
CENTER_X = 64
CENTER_Y = 32
NEAR = 12 << 16


def s16(v: int) -> int:
    return v - 65536 if v >= 32768 else v


@dataclass(frozen=True)
class Thing:
    x: int
    y: int
    angle: int
    kind: int
    flags: int


@dataclass(frozen=True)
class Line:
    v1: int
    v2: int
    flags: int
    special: int
    tag: int
    right: int
    left: int


@dataclass(frozen=True)
class Side:
    x_offset: int
    y_offset: int
    top: int
    bottom: int
    middle: int
    sector: int


@dataclass(frozen=True)
class Sector:
    floor: int
    ceiling: int
    floor_pic: int
    ceiling_pic: int
    light: int
    special: int
    tag: int


@dataclass(frozen=True)
class Seg:
    v1: int
    v2: int
    angle: int
    line: int
    side: int
    offset: int


@dataclass(frozen=True)
class Node:
    x: int
    y: int
    dx: int
    dy: int
    bbox: tuple[int, ...]
    children: tuple[int, int]


class Asset:
    def __init__(self, path: Path = ASSET) -> None:
        self.data = path.read_bytes()
        (magic, version, header, maps, textures, flats, sprites,
         sky, tex_table, flat_table, sprite_table, map_table, total) = struct.unpack_from(
            "<4sHHHHHHIIIIII", self.data, 0
        )
        assert magic == b"DLCH" and version == 1 and header == 64
        self.maps, self.textures, self.flats, self.sprites = maps, textures, flats, sprites
        self.sky, self.tex_table, self.flat_table = sky, tex_table, flat_table
        self.sprite_table, self.map_table, self.total = sprite_table, map_table, total
        self._map_cache: dict[int, dict] = {}

    def texture(self, i: int) -> tuple[int, int, int, int, int]:
        h, w, height, off, col_bytes, flags = struct.unpack_from(
            "<IHHIHH", self.data, self.tex_table + i * 16
        )
        return w, height, off, col_bytes, flags

    def tex_bit(self, i: int, u: int, v: int) -> bool:
        w, height, off, col_bytes, _ = self.texture(i)
        if w == 0 or height == 0 or v < 0 or v >= height:
            return False
        u %= w
        byte = self.data[off + u * col_bytes + (v >> 3)]
        return bool(byte & (1 << (v & 7)))

    def tex_opaque(self, i: int, u: int, v: int) -> bool:
        w, height, off, col_bytes, flags = self.texture(i)
        if not (flags & 1):
            return True
        if w == 0 or height == 0 or v < 0 or v >= height:
            return False
        u %= w
        mask_off = off + w * col_bytes
        byte = self.data[mask_off + u * col_bytes + (v >> 3)]
        return bool(byte & (1 << (v & 7)))

    def map(self, index: int) -> dict:
        if index in self._map_cache:
            return self._map_cache[index]
        entry = struct.unpack_from("<H9H9I", self.data, self.map_table + index * 56)
        _id, *rest = entry
        counts = rest[:9]
        offsets = rest[9:]
        names = ("things", "linedefs", "sidedefs", "vertexes", "segs",
                 "ssectors", "nodes", "sectors", "blockmap")
        out = {"id": _id, "counts": dict(zip(names, counts)),
               "offsets": dict(zip(names, offsets))}
        self._map_cache[index] = out
        return out

    def thing(self, m: int, i: int) -> Thing:
        off = self.map(m)["offsets"]["things"] + i * 10
        return Thing(*struct.unpack_from("<hhHHH", self.data, off))

    def line(self, m: int, i: int) -> Line:
        off = self.map(m)["offsets"]["linedefs"] + i * 14
        return Line(*struct.unpack_from("<HHHHHHH", self.data, off))

    def side(self, m: int, i: int) -> Side:
        if i == 0xFFFF:
            raise IndexError("no sidedef")
        off = self.map(m)["offsets"]["sidedefs"] + i * 12
        return Side(*struct.unpack_from("<hhHHHH", self.data, off))

    def vertex(self, m: int, i: int) -> tuple[int, int]:
        off = self.map(m)["offsets"]["vertexes"] + i * 4
        return struct.unpack_from("<hh", self.data, off)

    def seg(self, m: int, i: int) -> Seg:
        off = self.map(m)["offsets"]["segs"] + i * 12
        return Seg(*struct.unpack_from("<HHhHHh", self.data, off))

    def ssector(self, m: int, i: int) -> tuple[int, int]:
        off = self.map(m)["offsets"]["ssectors"] + i * 4
        return struct.unpack_from("<HH", self.data, off)

    def node(self, m: int, i: int) -> Node:
        off = self.map(m)["offsets"]["nodes"] + i * 28
        vals = struct.unpack_from("<4h8h2H", self.data, off)
        return Node(*vals[:4], tuple(vals[4:12]), (vals[12], vals[13]))

    def sector(self, m: int, i: int) -> Sector:
        off = self.map(m)["offsets"]["sectors"] + i * 12
        return Sector(*struct.unpack_from("<hhHHBBH", self.data, off))


class Renderer:
    def __init__(self, asset: Asset, map_index: int, camx: float, camy: float, angle: float) -> None:
        self.a = asset
        self.m = map_index
        self.camx = int(camx * 65536)
        self.camy = int(camy * 65536)
        self.angle = int(angle * 4096 / 360) & 4095
        self.cos = self._sin(self.angle + 1024)
        self.sin = self._sin(self.angle)
        self.frame = [[False] * 128 for _ in range(64)]
        self.zbuf = [[0] * 128 for _ in range(64)]
        self.ssector = self.find_subsector(self.camx, self.camy)
        self.viewz = self.a.sector(self.m, self._sector_of_ss(self.ssector)).floor + 41

    @staticmethod
    def _sin(angle: int) -> int:
        # 8.8 sine, 4096 angle units/turn.
        import math
        return int(round(math.sin(angle * 2 * math.pi / 4096) * 256))

    def find_subsector(self, x: int, y: int) -> int:
        node = self.a.map(self.m)["counts"]["nodes"] - 1
        for _ in range(512):
            n = self.a.node(self.m, node)
            side = self.point_side(n, x, y)
            child = n.children[side]
            if child & 0x8000:
                return child & 0x7FFF
            node = child
        raise RuntimeError("BSP cycle")

    @staticmethod
    def point_side(n: Node, x: int, y: int) -> int:
        dx = (x >> 16) - n.x
        dy = (y >> 16) - n.y
        return 0 if dx * n.dy - dy * n.dx > 0 else 1

    def _sector_of_ss(self, ss: int) -> int:
        count, first = self.a.ssector(self.m, ss)
        seg = self.a.seg(self.m, first)
        line = self.a.line(self.m, seg.line)
        side = line.right if seg.side == 0 else line.left
        return self.a.side(self.m, side).sector

    def view(self, x: int, y: int) -> tuple[int, int]:
        dx = (x << 16) - self.camx
        dy = (y << 16) - self.camy
        # 16.16 * 8.8 -> 16.16
        depth = ((dx >> 8) * self.cos + (dy >> 8) * self.sin)
        lat = ((-dx >> 8) * self.sin + (dy >> 8) * self.cos)
        return lat, depth

    def project(self, lat: int, depth: int) -> int:
        if depth <= 0:
            return 0
        z = depth >> 8
        if z == 0:
            return 0
        return CENTER_X + tdiv((lat >> 8) * FOCAL, z)

    def screen_y(self, z: int, depth: int) -> int:
        if depth <= 0:
            return CENTER_Y
        d = depth >> 16
        if d < 1:
            d = 1
        return CENTER_Y - tdiv((z - self.viewz) * FOCAL, d)

    def plot(self, x: int, y: int, on: bool, depth: int) -> None:
        if 0 <= x < 128 and 0 <= y < 64:
            self.frame[y][x] = on
            if on:
                self.zbuf[y][x] = depth >> 8

    def render(self) -> None:
        self.render_node(self.a.map(self.m)["counts"]["nodes"] - 1)

    def render_node(self, index: int) -> None:
        n = self.a.node(self.m, index)
        side = self.point_side(n, self.camx, self.camy)
        far = n.children[side ^ 1]
        near = n.children[side]
        self.render_child(far)
        self.render_child(near)

    def render_child(self, child: int) -> None:
        if child & 0x8000:
            self.render_subsector(child & 0x7FFF)
        else:
            self.render_node(child)

    def render_subsector(self, ss: int) -> None:
        count, first = self.a.ssector(self.m, ss)
        for i in range(count):
            self.render_seg(first + i)

    def render_seg(self, index: int) -> None:
        a = self.a
        seg = a.seg(self.m, index)
        line = a.line(self.m, seg.line)
        side_index = line.right if seg.side == 0 else line.left
        if side_index == 0xFFFF:
            return
        side = a.side(self.m, side_index)
        front = side.sector
        if seg.side == 0:
            back = a.side(self.m, line.left).sector if line.left != 0xFFFF else -1
        else:
            back = a.side(self.m, line.right).sector if line.right != 0xFFFF else -1
        if front == back:
            return
        v1 = a.vertex(self.m, seg.v1)
        v2 = a.vertex(self.m, seg.v2)
        l1, d1 = self.view(*v1)
        l2, d2 = self.view(*v2)
        x1 = self.project(l1, d1)
        x2 = self.project(l2, d2)
        u1 = seg.offset + side.x_offset
        u2 = u1 + int(((v2[0] - v1[0]) ** 2 + (v2[1] - v1[1]) ** 2) ** 0.5)
        if d1 <= NEAR and d2 <= NEAR:
            return
        if d1 <= NEAR:
            t = ratio16(NEAR - d1, d2 - d1)
            x1 = self.project(interp16(l1, l2, t), NEAR)
            d1 = NEAR
            u1 = interp16(u1, u2, t)
        elif d2 <= NEAR:
            t = ratio16(NEAR - d2, d1 - d2)
            x2 = self.project(interp16(l2, l1, t), NEAR)
            d2 = NEAR
            u2 = interp16(u2, u1, t)
        if x1 < x2:
            return
        x1, x2 = x2, x1
        d1, d2 = d2, d1
        u1, u2 = u2, u1
        x0 = max(0, x1)
        x3 = min(127, x2)
        if x0 > x3 or x2 == x1:
            return
        du = tdiv((u2 - u1) * 65536, (x2 - x1))
        dd = tdiv(d2 - d1, (x2 - x1))
        floor0 = a.sector(self.m, front)
        if back < 0:
            bands = [(floor0.ceiling, floor0.floor, side.middle)]
        else:
            back0 = a.sector(self.m, back)
            bands = []
            if back0.ceiling < floor0.ceiling:
                bands.append((floor0.ceiling, back0.ceiling, side.top))
            if back0.floor > floor0.floor:
                bands.append((back0.floor, floor0.floor, side.bottom))
            if side.middle != 0xFFFF:
                bands.append((min(floor0.ceiling, back0.ceiling),
                              max(floor0.floor, back0.floor), side.middle))
        for x in range(x0, x3 + 1):
            depth = d1 + dd * (x - x1)
            if depth <= NEAR:
                continue
            u = u1 + ((du * (x - x1)) >> 16)
            for top, bottom, tex in bands:
                if tex == 0xFFFF or top <= bottom:
                    continue
                ytop = self.screen_y(top, depth)
                ybot = self.screen_y(bottom, depth)
                y0, y1 = max(0, ytop), min(63, ybot - 1)
                if y0 > y1:
                    continue
                tw = a.texture(tex)[0]
                th = a.texture(tex)[1]
                if tw == 0 or th == 0 or ybot == ytop:
                    continue
                for y in range(y0, y1 + 1):
                    v = (tdiv((y - ytop) * th, ybot - ytop) + side.y_offset) % th
                    if not a.tex_opaque(tex, u, v):
                        continue
                    self.plot(x, y, a.tex_bit(tex, u, v), depth)


def main() -> None:
    import argparse
    ap = argparse.ArgumentParser()
    ap.add_argument("--map", default="E1M1")
    ap.add_argument("--x", type=float)
    ap.add_argument("--y", type=float)
    ap.add_argument("--angle", type=float, default=90)
    ap.add_argument("--out", default="/tmp/doom_ref.pbm")
    args = ap.parse_args()
    a = Asset()
    m = 0 if args.map == "E1M1" else 1
    x = args.x if args.x is not None else (1056 if m == 0 else -32)
    y = args.y if args.y is not None else (-3616 if m == 0 else -240)
    r = Renderer(a, m, x, y, args.angle)
    r.render()
    # Binary PBM: 1 = black in PBM, so write inverted bits.
    out = bytearray(b"P4\n128 64\n")
    for row in r.frame:
        for bx in range(0, 128, 8):
            byte = 0
            for bit in range(8):
                if not row[bx + bit]:
                    byte |= 1 << (7 - bit)
            out.append(byte)
    Path(args.out).write_bytes(out)
    print(f"map={args.map} cam=({x},{y}) angle={args.angle} set={sum(sum(r) for r in r.frame)} out={args.out}")


if __name__ == "__main__":
    main()
