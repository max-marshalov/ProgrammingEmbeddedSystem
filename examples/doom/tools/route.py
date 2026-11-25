#!/usr/bin/env python3
"""Sector-graph route generator for the E1M1/E1M2 walkthrough.

Nodes are sectors; edges are two-sided lines with a 56-unit opening or a door.
The path is validated against sector containment, one-sided walls and clearance.
This is deliberately conservative: if a straight leg leaves the sector union,
the generator fails instead of emitting a wall-clipping route.
"""
from __future__ import annotations

import argparse
import math
from collections import deque
from pathlib import Path
from typing import Iterable

from map import MapData, parse_map
from wad import Wad

DOOR_SPECIALS = {1, 31, 26, 27, 28}
LIFT_SPECIALS = {62, 88}
PLAYER_RADIUS = 16
PLAYER_HEIGHT = 56
CLEAR = PLAYER_RADIUS - 1


class RouteError(RuntimeError):
    pass


def sector_edges(m: MapData, sector: int) -> list[tuple[int, int, int, int]]:
    out = []
    for line in m.linedefs:
        for side_index, which in ((line.right, 0), (line.left, 1)):
            if side_index == 0xFFFF:
                continue
            if m.sidedefs[side_index].sector != sector:
                continue
            a = m.vertexes[line.v1]
            b = m.vertexes[line.v2]
            out.append((a.x, a.y, b.x, b.y))
    return out


def inside_sector(m: MapData, sector: int, x: float, y: float) -> bool:
    # Even-odd ray cast over every boundary edge of the sector. Sectors can be
    # concave and can have holes, so a centroid test alone is not enough.
    inside = False
    for x1, y1, x2, y2 in sector_edges(m, sector):
        if (y1 > y) != (y2 > y):
            xin = x1 + (y - y1) * (x2 - x1) / (y2 - y1)
            if xin > x:
                inside = not inside
    return inside


def sector_at(m: MapData, x: float, y: float) -> int | None:
    for s in range(len(m.sectors)):
        if inside_sector(m, s, x, y):
            return s
    return None


def point_seg_dist2(px: float, py: float, ax: float, ay: float, bx: float, by: float) -> float:
    dx, dy = bx - ax, by - ay
    if dx == 0 and dy == 0:
        return (px - ax) ** 2 + (py - ay) ** 2
    t = max(0.0, min(1.0, ((px - ax) * dx + (py - ay) * dy) / (dx * dx + dy * dy)))
    qx, qy = ax + t * dx, ay + t * dy
    return (px - qx) ** 2 + (py - qy) ** 2


def opening(m: MapData, line) -> tuple[int, int, int]:
    a = m.sidedefs[line.right].sector
    b = m.sidedefs[line.left].sector
    h = min(m.sectors[a].ceiling_height, m.sectors[b].ceiling_height) - max(
        m.sectors[a].floor_height, m.sectors[b].floor_height
    )
    return a, b, h


def edges(m: MapData) -> dict[int, list[tuple[int, int, float, float]]]:
    g: dict[int, list[tuple[int, int, float, float]]] = {i: [] for i in range(len(m.sectors))}
    for li, line in enumerate(m.linedefs):
        if line.left == 0xFFFF:
            continue
        a, b, h = opening(m, line)
        sa, sb = m.sectors[a], m.sectors[b]
        doorish = (
            line.special in (DOOR_SPECIALS | LIFT_SPECIALS)
            or sa.tag != 0 or sb.tag != 0
            or sa.floor_height == sa.ceiling_height
            or sb.floor_height == sb.ceiling_height
        )
        if h < PLAYER_HEIGHT and not doorish:
            continue
        va, vb = m.vertexes[line.v1], m.vertexes[line.v2]
        mx, my = (va.x + vb.x) / 2, (va.y + vb.y) / 2
        # Shift 6 units into the destination side along the line normal.
        dx, dy = vb.x - va.x, vb.y - va.y
        n = math.hypot(dx, dy) or 1
        # Right normal points into sector a (front); left into b.
        nx, ny = dy / n, -dx / n
        pa = (mx + nx * 6, my + ny * 6) if inside_sector(m, a, mx + nx * 6, my + ny * 6) else (mx, my)
        pb = (mx - nx * 6, my - ny * 6) if inside_sector(m, b, mx - nx * 6, my - ny * 6) else (mx, my)
        g[a].append((b, li, pb[0], pb[1]))
        g[b].append((a, li, pa[0], pa[1]))
    return g


def find_sector(m: MapData, x: int, y: int) -> int:
    # BSP lookup, then polygon check; the leaf may be void.
    node = len(m.nodes) - 1
    for _ in range(256):
        n = m.nodes[node]
        dx = (x << 16) - n.x
        dy = (y << 16) - n.y
        side = 0 if dx * n.dy - dy * n.dx > 0 else 1
        child = n.children[side]
        if child & 0x8000:
            ss = child & 0x7FFF
            seg = m.segs[m.subsectors[ss].first]
            line = m.linedefs[seg.linedef]
            side_index = line.right if seg.side == 0 else line.left
            s = m.sidedefs[side_index].sector
            if inside_sector(m, s, x, y):
                return s
            break
        node = child
    s = sector_at(m, x, y)
    if s is None:
        raise RouteError(f"point ({x},{y}) is not inside any sector")
    return s


def find_exit(m: MapData, exit_sector: int) -> tuple[float, float, int]:
    for li, line in enumerate(m.linedefs):
        if line.special != 11 or line.right == 0xFFFF:
            continue
        front = m.sidedefs[line.right].sector
        if front != exit_sector:
            continue
        a, b = m.vertexes[line.v1], m.vertexes[line.v2]
        mx, my = (a.x + b.x) / 2, (a.y + b.y) / 2
        dx, dy = b.x - a.x, b.y - a.y
        n = math.hypot(dx, dy) or 1
        # Front sector is to the right of v1->v2.
        nx, ny = dy / n, -dx / n
        for dist in (48, 40, 32, 24, 20):
            px, py = mx + nx * dist, my + ny * dist
            if inside_sector(m, front, px, py):
                return px, py, li
    raise RouteError(f"no exit line in sector {exit_sector}")


def local_path(m: MapData, sector: int, a: tuple[int, int], b: tuple[int, int]) -> list[tuple[int, int]]:
    """A* inside one sector on a 2-unit grid; used for concave start/exit rooms."""
    import heapq
    step = 2
    x0 = min(v.x for v in m.vertexes) - 1
    y0 = min(v.y for v in m.vertexes) - 1
    def cell(p):
        return ((p[0] - x0) // step, (p[1] - y0) // step)
    def pt(c):
        return (x0 + c[0] * step + step // 2, y0 + c[1] * step + step // 2)
    start, goal = cell(a), cell(b)
    def walkable(c):
        p = pt(c)
        return inside_sector(m, sector, p[0], p[1])
    q = [(0, start)]
    prev = {start: None}
    cost = {start: 0}
    while q:
        _, c = heapq.heappop(q)
        if c == goal:
            break
        for dx, dy in ((1,0),(-1,0),(0,1),(0,-1),(1,1),(1,-1),(-1,1),(-1,-1)):
            n = (c[0] + dx, c[1] + dy)
            if n in prev or not walkable(n):
                continue
            g = cost[c] + (14 if dx and dy else 10)
            h = (abs(n[0] - goal[0]) + abs(n[1] - goal[1])) * 10
            prev[n] = c
            cost[n] = g
            heapq.heappush(q, (g + h, n))
    if goal not in prev:
        raise RouteError(f"no local path in sector {sector} {a}->{b}")
    path = []
    c = goal
    while c is not None:
        path.append(pt(c))
        c = prev[c]
    path.reverse()
    path[0] = a
    path[-1] = b
    return path


def line_blocks(m: MapData, li: int) -> bool:
    l = m.linedefs[li]
    if l.left == 0xFFFF:
        return True
    a = m.sectors[m.sidedefs[l.right].sector]
    b = m.sectors[m.sidedefs[l.left].sector]
    if b.ceiling_height - b.floor_height < 56:
        return True
    opening = min(a.ceiling_height, b.ceiling_height) - max(a.floor_height, b.floor_height)
    return opening < 56


def clearance(m: MapData, x: float, y: float) -> float:
    best = 1e9
    for li in range(len(m.linedefs)):
        if not line_blocks(m, li):
            continue
        l = m.linedefs[li]
        v1, v2 = m.vertexes[l.v1], m.vertexes[l.v2]
        dx, dy = v2.x - v1.x, v2.y - v1.y
        ll = dx * dx + dy * dy
        if ll == 0:
            d = math.hypot(x - v1.x, y - v1.y)
        else:
            t = max(0.0, min(1.0, ((x - v1.x) * dx + (y - v1.y) * dy) / ll))
            d = math.hypot(x - (v1.x + t * dx), y - (v1.y + t * dy))
        best = min(best, d)
    return best


def nudge(m: MapData, p: tuple[int, int]) -> tuple[int, int]:
    if clearance(m, p[0], p[1]) >= 16:
        return p
    s = sector_at(m, p[0], p[1])
    import math as _m
    for radius in range(4, 65, 4):
        for k in range(16):
            a = k * 2 * _m.pi / 16
            q = (int(p[0] + radius * _m.cos(a)), int(p[1] + radius * _m.sin(a)))
            if (s is None or sector_at(m, q[0], q[1]) == s) and clearance(m, q[0], q[1]) >= 16:
                return q
    raise RouteError(f"no clearance near {p}")


def route(m: MapData, start_xy: tuple[int, int]) -> list[tuple[int, int]]:
    start = find_sector(m, *start_xy)
    g = edges(m)
    q = deque([start])
    prev: dict[int, tuple[int, int, int, int] | None] = {start: None}
    while q:
        s = q.popleft()
        for t, li, wx, wy in g[s]:
            if t in prev:
                continue
            prev[t] = (s, li, int(wx), int(wy))
            q.append(t)
    exits = []
    for li, line in enumerate(m.linedefs):
        if line.special == 11 and line.right != 0xFFFF:
            exits.append(m.sidedefs[line.right].sector)
    target = next((s for s in exits if s in prev), None)
    if target is None:
        raise RouteError("exit sector is unreachable")
    chain = []
    s = target
    while prev[s] is not None:
        p, li, wx, wy = prev[s]  # type: ignore[misc]
        chain.append((s, li, wx, wy))
        s = p
    chain.reverse()
    def centroid(sector: int) -> tuple[int, int]:
        e = sector_edges(m, sector)
        if not e:
            return start_xy
        xs = [p[0] for p in e] + [p[2] for p in e]
        ys = [p[1] for p in e] + [p[3] for p in e]
        cx, cy = int(sum(xs) / len(xs)), int(sum(ys) / len(ys))
        if inside_sector(m, sector, cx, cy):
            return cx, cy
        x0, x1 = min(xs), max(xs)
        y0, y1 = min(ys), max(ys)
        best = None
        bestd = -1.0
        for gy in range(1, 20):
            for gx in range(1, 20):
                px = x0 + (x1 - x0) * gx // 20
                py = y0 + (y1 - y0) * gy // 20
                if not inside_sector(m, sector, px, py):
                    continue
                d = min(
                    (point_seg_dist2(px, py, m.vertexes[l.v1].x, m.vertexes[l.v1].y,
                                     m.vertexes[l.v2].x, m.vertexes[l.v2].y)
                     for l in m.linedefs if l.left == 0xFFFF),
                    default=1e9,
                )
                if d > bestd:
                    bestd, best = d, (px, py)
        if best is not None:
            return best
        raise RouteError(f"sector {sector} has no interior sample")

    pts = [start_xy]
    cur = start
    for s, li, wx, wy in chain:
        c = centroid(cur)
        if c != pts[-1]:
            pts.append(c)
        pts.append((wx, wy))
        cur = s
    c = centroid(cur)
    if c != pts[-1]:
        pts.append(c)
    ex, ey, _ = find_exit(m, target)
    pts.append((int(ex), int(ey)))
    # Subdivide any leg that leaves the sector union. The midpoint search is
    # enough for the small concave sectors in E1M1/E1M2; failure is explicit.
    out = [pts[0]]
    for b in pts[1:]:
        a = out[-1]
        if leg_ok(m, a, b):
            out.append(b)
            continue
        sa = sector_at(m, *a)
        sb = sector_at(m, *b)
        if sa is not None and sa == sb:
            out.extend(local_path(m, sa, a, b)[1:])
            continue
        raise RouteError(f"leg {a}->{b} crosses a void between sectors {sa} and {sb}")
    return [nudge(m, p) for p in out]



def leg_ok(m: MapData, a: tuple[int, int], b: tuple[int, int]) -> bool:
    (x1, y1), (x2, y2) = a, b
    n = max(1, int(math.hypot(x2 - x1, y2 - y1) / 4))
    for k in range(n + 1):
        x = x1 + (x2 - x1) * k / n
        y = y1 + (y2 - y1) * k / n
        if sector_at(m, x, y) is None:
            return False
    return True


def validate(m: MapData, pts: list[tuple[int, int]]) -> None:
    for i in range(len(pts) - 1):
        (x1, y1), (x2, y2) = pts[i], pts[i + 1]
        n = max(1, int(math.hypot(x2 - x1, y2 - y1) / 4))
        for k in range(n + 1):
            x = x1 + (x2 - x1) * k / n
            y = y1 + (y2 - y1) * k / n
            s = sector_at(m, x, y)
            if s is None:
                raise RouteError(f"leg {i} leaves sectors at ({x:.1f},{y:.1f})")
            h = m.sectors[s].ceiling_height - m.sectors[s].floor_height
            if h < PLAYER_HEIGHT and m.sectors[s].tag == 0 and m.sectors[s].floor_height != m.sectors[s].ceiling_height and m.sectors[s].special not in (0, 9):
                # Doors are allowed only while their sector is the target of a door line.
                if not any(
                    (l.special in (DOOR_SPECIALS | LIFT_SPECIALS))
                    and (m.sidedefs[l.right].sector == s or (l.left != 0xFFFF and m.sidedefs[l.left].sector == s))
                    for l in m.linedefs
                ):
                    raise RouteError(f"leg {i} enters low sector {s} (h={h}) at ({x:.1f},{y:.1f})")


def emit(routes: dict[int, list[tuple[int, int]]], out: Path) -> None:
    lines = ["// Generated by tools/route.py; do not edit."]
    for m, pts in routes.items():
        for axis, values in (("X", [p[0] for p in pts]), ("Y", [p[1] for p in pts])):
            chunks = [values[i : i + 64] for i in range(0, len(values), 64)]
            for ci, chunk in enumerate(chunks):
                name = f"R{axis}{m}_{ci}"
                lines.append(f"static {name}: i32[{len(chunk)}] = [")
                lines.extend(f"    {v}," for v in chunk[:-1])
                lines.append(f"    {chunk[-1]}")
                lines.append("];")
        for axis in "XY":
            values = [p[0] if axis == "X" else p[1] for p in pts]
            chunks = [values[i : i + 64] for i in range(0, len(values), 64)]
            lines.append(f"fn {axis}{m}(i: u32) -> i32 {{")
            for ci in range(len(chunks)):
                lo, hi = ci * 64, min(len(values), (ci + 1) * 64)
                lines.append(f"    if i < {hi}u32 {{ return R{axis}{m}_{ci}[i - {lo}u32]; }}")
            lines.append("    return 0;")
            lines.append("}")
    lines.append("pub fn count(map_index: u32) -> u32 { if map_index == 0u32 { return %d; } return %d; }" % (len(routes[0]), len(routes[1])))
    lines.append("pub fn x(map_index: u32, i: u32) -> i32 { if map_index == 0u32 { return X0(i); } return X1(i); }")
    lines.append("pub fn y(map_index: u32, i: u32) -> i32 { if map_index == 0u32 { return Y0(i); } return Y1(i); }")
    lines.append("pub fn angle(map_index: u32, i: u32) -> i32 { return 0; }")
    lines.append("pub fn key_index() -> u32 { return 0; }")
    out.write_text("\n".join(lines) + "\n")


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--wad", type=Path, default=Path("/tmp/wadpkg/usr/share/games/doom/doom1.wad"))
    ap.add_argument("--out", type=Path, default=Path("examples/doom/src/route.luch"))
    args = ap.parse_args()
    w = Wad.from_path(args.wad)
    routes = {}
    for mi, name in enumerate(("E1M1", "E1M2")):
        m = parse_map(w, name)
        thing = next(t for t in m.things if t.kind == 1)
        pts = route(m, (thing.x, thing.y))
        validate(m, pts)
        print(f"{name}: {len(pts)} waypoints, {len(pts) - 2} sector hops")
        routes[mi] = pts
    emit(routes, args.out)


if __name__ == "__main__":
    main()
