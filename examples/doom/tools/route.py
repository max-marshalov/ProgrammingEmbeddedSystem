#!/usr/bin/env python3
"""Stateful route generator for the E1M1/E1M2 radius-16 walkthrough.

The graph state is (sector, keys, open_gate_mask). A door or lift is a gate:
using/crossing its trigger opens the target sector, and movement through the
target is legal only once that gate is open. The generated route contains
MOVE, USE, CROSS, FIRE, EXIT and WAIT waypoints consumed by autopilot.luch.
"""
from __future__ import annotations

import argparse
import heapq
import math
from dataclasses import dataclass
from pathlib import Path

from map import MapData, parse_map
from wad import Wad

PLAYER_RADIUS = 16
PLAYER_HEIGHT = 56
STEP_HEIGHT = 24
CLEAR = PLAYER_RADIUS + 6
USE_RANGE = 64

ACT_MOVE = 0
ACT_USE = 1
ACT_CROSS = 2
ACT_FIRE = 3
ACT_EXIT = 4
ACT_WAIT = 5

DOOR_USE = {1, 26, 27, 28, 31, 103}
DOOR_FIRE = {46}
LIFT_USE = {62}
LIFT_CROSS = {88}
FLOOR_CROSS = {36}
GATE_SPECIALS = DOOR_USE | DOOR_FIRE | LIFT_USE | LIFT_CROSS | FLOOR_CROSS

KEY_BITS = {5: 1, 40: 1, 6: 2, 39: 2, 13: 4, 38: 4}
KEY_NAMES = {1: "blue", 2: "yellow", 4: "red"}


class RouteError(RuntimeError):
    pass


@dataclass(frozen=True)
class Gate:
    sector: int
    bit: int
    kind: str          # door / lift / floor
    top: int           # door ceiling offset; unused otherwise


@dataclass(frozen=True)
class Edge:
    src: int
    dst: int
    line: int
    action: str | None
    bits: int
    special: int
    cost: int


@dataclass
class Point:
    x: int
    y: int
    action: int = ACT_MOVE
    arg: int = 0
    angle: int = 0
    wait: int = 0
    bits: int = 0


_SECTOR_EDGES: dict[tuple[int, int], list[tuple[int, int, int, int]]] = {}


def sector_edges(m: MapData, sector: int) -> list[tuple[int, int, int, int]]:
    key = (id(m), sector)
    cached = _SECTOR_EDGES.get(key)
    if cached is not None:
        return cached
    out = []
    for line in m.linedefs:
        for side_index in (line.right, line.left):
            if side_index == 0xFFFF:
                continue
            if m.sidedefs[side_index].sector != sector:
                continue
            a, b = m.vertexes[line.v1], m.vertexes[line.v2]
            out.append((a.x, a.y, b.x, b.y))
    _SECTOR_EDGES[key] = out
    return out


def inside_sector(m: MapData, sector: int, x: float, y: float) -> bool:
    inside = False
    for x1, y1, x2, y2 in sector_edges(m, sector):
        if (y1 > y) != (y2 > y):
            xin = x1 + (y - y1) * (x2 - x1) / (y2 - y1)
            if xin > x:
                inside = not inside
    return inside


def point_seg_dist2(px: float, py: float, ax: float, ay: float, bx: float, by: float) -> float:
    dx, dy = bx - ax, by - ay
    if dx == 0 and dy == 0:
        return (px - ax) ** 2 + (py - ay) ** 2
    t = max(0.0, min(1.0, ((px - ax) * dx + (py - ay) * dy) / (dx * dx + dy * dy)))
    qx, qy = ax + t * dx, ay + t * dy
    return (px - qx) ** 2 + (py - qy) ** 2


def find_sector(m: MapData, x: int, y: int) -> int:
    node = len(m.nodes) - 1
    for _ in range(256):
        n = m.nodes[node]
        dx = x - n.x
        dy = y - n.y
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
    for s in range(len(m.sectors)):
        if inside_sector(m, s, x, y):
            return s
    raise RouteError(f"point ({x},{y}) is not inside any sector")


def sector_at(m: MapData, x: float, y: float) -> int | None:
    xi, yi = int(x), int(y)
    try:
        return find_sector(m, xi, yi)
    except RouteError:
        # A sample can land exactly on a portal or a vertex. Probe the
        # immediate neighbourhood before declaring it void.
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1), (2, 0), (-2, 0), (0, 2), (0, -2)):
            try:
                return find_sector(m, xi + dx, yi + dy)
            except RouteError:
                continue
        return None


def front_back(m: MapData, li: int) -> tuple[int, int]:
    line = m.linedefs[li]
    if line.right == 0xFFFF or line.left == 0xFFFF:
        raise RouteError(f"line {li} is one-sided")
    return m.sidedefs[line.right].sector, m.sidedefs[line.left].sector


def line_mid(m: MapData, li: int) -> tuple[float, float]:
    a, b = m.vertexes[m.linedefs[li].v1], m.vertexes[m.linedefs[li].v2]
    return (a.x + b.x) / 2, (a.y + b.y) / 2


def normal_into(m: MapData, li: int, sector: int) -> tuple[float, float]:
    a, b = m.vertexes[m.linedefs[li].v1], m.vertexes[m.linedefs[li].v2]
    dx, dy = b.x - a.x, b.y - a.y
    n = math.hypot(dx, dy) or 1.0
    nx, ny = dy / n, -dx / n
    line = m.linedefs[li]
    if line.left == 0xFFFF:
        if m.sidedefs[line.right].sector == sector:
            return nx, ny
        raise RouteError(f"line {li} is not adjacent to sector {sector}")
    front, back = front_back(m, li)
    if sector == front:
        return nx, ny
    if sector == back:
        return -nx, -ny
    raise RouteError(f"line {li} is not adjacent to sector {sector}")


def angle_to(m: MapData, li: int, x: int, y: int) -> int:
    mx, my = line_mid(m, li)
    a = math.atan2(my - y, mx - x)
    return int(round(a * 4096 / (2 * math.pi))) & 4095


def target_sectors(m: MapData, li: int) -> tuple[int, ...]:
    line = m.linedefs[li]
    if line.special not in GATE_SPECIALS:
        return ()
    if line.tag != 0:
        return tuple(i for i, s in enumerate(m.sectors) if s.tag == line.tag)
    if line.special in (88, 36, 46):
        return ()
    front, back = front_back(m, li)
    return (back,)


def build_gates(m: MapData) -> tuple[dict[int, Gate], dict[int, list[int]]]:
    gates: dict[int, Gate] = {}
    by_line: dict[int, list[int]] = {}
    bit = 1
    for li, line in enumerate(m.linedefs):
        if line.special not in GATE_SPECIALS:
            continue
        targets = target_sectors(m, li)
        if not targets:
            continue
        if line.special in DOOR_USE:
            kind = "door"
        elif line.special in LIFT_USE | LIFT_CROSS:
            kind = "lift"
        else:
            kind = "floor"
        for s in targets:
            if s not in gates:
                gates[s] = Gate(s, bit, kind, 72)
                bit <<= 1
            by_line.setdefault(li, []).append(gates[s].bit)
    if bit > (1 << 30):
        raise RouteError("too many gates for a 32-bit state")
    return gates, by_line


def mask(gates: dict[int, Gate], sectors: tuple[int, ...] | list[int]) -> int:
    out = 0
    for s in sectors:
        if s in gates:
            out |= gates[s].bit
    return out


def sector_keys(m: MapData, s: int) -> int:
    out = 0
    for t in m.things:
        if t.kind in KEY_BITS and find_sector(m, t.x, t.y) == s:
            out |= KEY_BITS[t.kind]
    return out


def dynamic_height(m: MapData, gates: dict[int, Gate], s: int, open_mask: int) -> tuple[int, int]:
    floor = m.sectors[s].floor_height
    ceiling = m.sectors[s].ceiling_height
    g = gates.get(s)
    if g is not None and (open_mask & g.bit):
        if g.kind == "door":
            ceiling = floor + g.top
    return floor, ceiling


def can_move(m: MapData, gates: dict[int, Gate], a: int, b: int, open_mask: int, ignore_step: bool = False) -> bool:
    ga, gb = gates.get(a), gates.get(b)
    if ga is not None and not (open_mask & ga.bit):
        return False
    if gb is not None and not (open_mask & gb.bit):
        return False
    fa, ca = dynamic_height(m, gates, a, open_mask)
    fb, cb = dynamic_height(m, gates, b, open_mask)
    if ignore_step:
        return True
    if abs(fb - fa) > STEP_HEIGHT:
        return False
    if min(ca, cb) - max(fa, fb) < PLAYER_HEIGHT:
        return False
    return True


def solve(m: MapData, start_xy: tuple[int, int]) -> tuple[list[Edge], dict[int, Gate]]:
    gates, by_line = build_gates(m)
    start = find_sector(m, *start_xy)
    exits = {m.sidedefs[l.right].sector for l in m.linedefs if l.special == 11 and l.right != 0xFFFF}
    start_keys = sector_keys(m, start)
    init = (start, start_keys, 0)
    dist: dict[tuple[int, int, int], int] = {init: 0}
    prev: dict[tuple[int, int, int], tuple[tuple[int, int, int], Edge] | None] = {init: None}
    heap = [(0, 0, init)]
    counter = 1
    goal: tuple[int, int, int] | None = None
    while heap:
        cost, _, state = heapq.heappop(heap)
        if dist.get(state) != cost:
            continue
        s, keys, open_mask = state
        if s in exits:
            goal = state
            break
        for li, line in enumerate(m.linedefs):
            if line.right == 0xFFFF or line.left == 0xFFFF:
                continue
            front, back = front_back(m, li)
            if s not in (front, back):
                continue
            other = back if s == front else front
            bits = mask(gates, target_sectors(m, li))
            spec = line.special
            # Use/fire actions stay in the current sector; S1 switches only work
            # from the front side.
            if spec in DOOR_USE | {46} or spec in LIFT_USE:
                if s == front:
                    if spec in (26, 27, 28):
                        need = {26: 1, 27: 2, 28: 4}[spec]
                        if not (keys & need):
                            continue
                    if bits and not (open_mask & bits):
                        action = "fire" if spec in DOOR_FIRE else "use"
                        ns = (s, keys, open_mask | bits)
                        nd = cost + (8 if spec not in LIFT_USE else 12)
                        if nd < dist.get(ns, 1 << 60):
                            dist[ns] = nd
                            prev[ns] = (state, Edge(s, s, li, action, bits, spec, nd - cost))
                            heapq.heappush(heap, (nd, counter, ns))
                            counter += 1
            # W1 crossings: the crossing itself opens the gate and changes sector.
            if spec in LIFT_CROSS | FLOOR_CROSS:
                if bits:
                    ns = (other, keys | sector_keys(m, other), open_mask | bits)
                    nd = cost + 16
                    if nd < dist.get(ns, 1 << 60):
                        dist[ns] = nd
                        prev[ns] = (state, Edge(s, other, li, "cross", bits, spec, nd - cost))
                        heapq.heappush(heap, (nd, counter, ns))
                        counter += 1
            # Ordinary movement, including movement through an already open
            # door/lift. A closed gate is never walkable.
            ga, gb = gates.get(s), gates.get(other)
            lift_step = (
                spec in LIFT_CROSS | FLOOR_CROSS
                or (ga is not None and ga.kind == "lift" and (open_mask & ga.bit))
                or (gb is not None and gb.kind == "lift" and (open_mask & gb.bit))
            )
            if can_move(m, gates, s, other, open_mask, ignore_step=lift_step):
                ns = (other, keys | sector_keys(m, other), open_mask)
                nd = cost + 1
                if nd < dist.get(ns, 1 << 60):
                    dist[ns] = nd
                    prev[ns] = (state, Edge(s, other, li, None, 0, spec, 1))
                    heapq.heappush(heap, (nd, counter, ns))
                    counter += 1
    if goal is None:
        raise RouteError("exit is unreachable at radius 16")
    edges: list[Edge] = []
    state = goal
    while prev[state] is not None:
        p, e = prev[state]  # type: ignore[misc]
        edges.append(e)
        state = p
    edges.reverse()
    return edges, gates


def local_path_step(m: MapData, sector: int, a: tuple[int, int], b: tuple[int, int],
                    gates: dict[int, Gate], open_mask: int, step: int = 4) -> list[tuple[int, int]]:
    import heapq
    x0 = min(v.x for v in m.vertexes) - 1
    y0 = min(v.y for v in m.vertexes) - 1

    def cell(p):
        return ((p[0] - x0) // step, (p[1] - y0) // step)

    def pt(c):
        return (x0 + c[0] * step + step // 2, y0 + c[1] * step + step // 2)

    start, goal = cell(a), cell(b)

    def walkable(c):
        p = pt(c)
        return inside_sector(m, sector, p[0], p[1]) and line_clearance(m, gates, open_mask, p[0], p[1]) >= CLEAR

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


def global_path(m: MapData, gates: dict[int, Gate], open_mask: int,
                a: tuple[int, int], b: tuple[int, int], step: int = 8) -> list[tuple[int, int]]:
    """A* over the whole map at one gate state."""
    x0 = min(v.x for v in m.vertexes) - 1
    y0 = min(v.y for v in m.vertexes) - 1

    def cell(p):
        return ((p[0] - x0) // step, (p[1] - y0) // step)

    def pt(c):
        return (x0 + c[0] * step + step // 2, y0 + c[1] * step + step // 2)

    start, goal = cell(a), cell(b)

    def walkable(c, is_goal=False):
        p = pt(c)
        s = sector_at(m, p[0], p[1])
        if s is None:
            return None
        if not is_goal and line_clearance(m, gates, open_mask, p[0], p[1]) < CLEAR:
            return None
        return s

    sg = walkable(start)
    if sg is not None and sg != walkable(goal, True):
        # The goal cell may be a portal sample; allow it regardless.
        pass
    q = [(0, start)]
    prev = {start: None}
    cost = {start: 0}
    sector_of = {start: sector_at(m, *pt(start))}
    while q:
        _, c = heapq.heappop(q)
        if c == goal:
            break
        cs = sector_of.get(c)
        for dx, dy in ((1,0),(-1,0),(0,1),(0,-1),(1,1),(1,-1),(-1,1),(-1,-1)):
            n = (c[0] + dx, c[1] + dy)
            if n in prev:
                continue
            ns = walkable(n, n == goal)
            if ns is None:
                continue
            if cs is not None and ns != cs:
                ga, gb = gates.get(cs), gates.get(ns)
                lift_step = (
                    (ga is not None and ga.kind == "lift" and (open_mask & ga.bit))
                    or (gb is not None and gb.kind == "lift" and (open_mask & gb.bit))
                )
                if not can_move(m, gates, cs, ns, open_mask, ignore_step=lift_step):
                    continue
            g = cost[c] + (14 if dx and dy else 10)
            h = (abs(n[0] - goal[0]) + abs(n[1] - goal[1])) * 10
            prev[n] = c
            cost[n] = g
            sector_of[n] = ns
            heapq.heappush(q, (g + h, n))
    if goal not in prev:
        raise RouteError(f"no global path {a}->{b}")
    path = []
    c = goal
    while c is not None:
        path.append(pt(c))
        c = prev[c]
    path.reverse()
    path[0] = a
    path[-1] = b
    return path


_INDEX = None
_INDEX_KEY = None


class ClearanceIndex:
    def __init__(self, m: MapData, gates: dict[int, Gate]):
        self.m = m
        self.cell = 64
        self.buckets: dict[tuple[int, int], list[int]] = {}
        for li, line in enumerate(m.linedefs):
            if line.right == 0xFFFF:
                continue
            blocking = line.left == 0xFFFF
            if not blocking:
                a = m.sidedefs[line.right].sector
                b = m.sidedefs[line.left].sector
                h = min(m.sectors[a].ceiling_height, m.sectors[b].ceiling_height) - max(
                    m.sectors[a].floor_height, m.sectors[b].floor_height
                )
                blocking = h < PLAYER_HEIGHT
            if not blocking:
                continue
            v1, v2 = m.vertexes[line.v1], m.vertexes[line.v2]
            x0 = min(v1.x, v2.x) - 64
            x1 = max(v1.x, v2.x) + 64
            y0 = min(v1.y, v2.y) - 64
            y1 = max(v1.y, v2.y) + 64
            for cy in range(y0 // self.cell, y1 // self.cell + 1):
                for cx in range(x0 // self.cell, x1 // self.cell + 1):
                    self.buckets.setdefault((cx, cy), []).append(li)

    def distance(self, x: float, y: float, gates: dict[int, Gate], open_mask: int) -> float:
        cx, cy = int(x) // self.cell, int(y) // self.cell
        best = 1e9
        for by in range(cy - 1, cy + 2):
            for bx in range(cx - 1, cx + 2):
                for li in self.buckets.get((bx, by), ()):
                    line = self.m.linedefs[li]
                    if line.right != 0xFFFF:
                        s = self.m.sidedefs[line.right].sector
                        g = gates.get(s)
                        if g is not None and (open_mask & g.bit):
                            continue
                    if line.left != 0xFFFF:
                        s = self.m.sidedefs[line.left].sector
                        g = gates.get(s)
                        if g is not None and (open_mask & g.bit):
                            continue
                    v1, v2 = self.m.vertexes[line.v1], self.m.vertexes[line.v2]
                    d = math.sqrt(point_seg_dist2(x, y, v1.x, v1.y, v2.x, v2.y))
                    if d < best:
                        best = d
        return best if best < 1e9 else 64.0


def index_for(m: MapData, gates: dict[int, Gate]) -> ClearanceIndex:
    global _INDEX, _INDEX_KEY
    key = (id(m), id(gates))
    if _INDEX_KEY != key:
        _INDEX = ClearanceIndex(m, gates)
        _INDEX_KEY = key
    return _INDEX


def line_clearance(m: MapData, gates: dict[int, Gate], open_mask: int, x: float, y: float) -> float:
    return index_for(m, gates).distance(x, y, gates, open_mask)


def approach(m: MapData, gates: dict[int, Gate], open_mask: int, li: int, sector: int) -> tuple[int, int]:
    mx, my = line_mid(m, li)
    nx, ny = normal_into(m, li, sector)
    for sign in (1, -1):
        for dist in (16, 18, 20, 24, 32, 40, 48, 56, 60):
            for tangent in (0, 8, -8, 16, -16, 24, -24):
                tx, ty = -ny, nx
                x = int(mx + sign * nx * dist + tx * tangent)
                y = int(my + sign * ny * dist + ty * tangent)
                s = sector_at(m, x, y)
                if s != sector:
                    continue
                if line_clearance(m, gates, open_mask, x, y) >= CLEAR:
                    return x, y
    raise RouteError(f"no approach point for line {li} from sector {sector}")


def landing(m: MapData, gates: dict[int, Gate], open_mask: int, li: int, sector: int) -> tuple[int, int]:
    mx, my = line_mid(m, li)
    nx, ny = normal_into(m, li, sector)
    for sign in (1, -1):
        for dist in (8, 10, 12, 16, 20, 24):
            x = int(mx + sign * nx * dist)
            y = int(my + sign * ny * dist)
            if sector_at(m, x, y) == sector:
                return x, y
    raise RouteError(f"no landing point for line {li} in sector {sector}")


def interior(m: MapData, gates: dict[int, Gate], open_mask: int, s: int) -> tuple[int, int] | None:
    edges = sector_edges(m, s)
    if not edges:
        return None
    xs = [p[0] for p in edges] + [p[2] for p in edges]
    ys = [p[1] for p in edges] + [p[3] for p in edges]
    cx, cy = int(sum(xs) / len(xs)), int(sum(ys) / len(ys))
    if inside_sector(m, s, cx, cy) and line_clearance(m, gates, open_mask, cx, cy) >= CLEAR:
        return cx, cy
    x0, x1, y0, y1 = min(xs), max(xs), min(ys), max(ys)
    best = None
    bestd = -1.0
    for gy in range(1, 16):
        for gx in range(1, 16):
            x = x0 + (x1 - x0) * gx // 16
            y = y0 + (y1 - y0) * gy // 16
            if not inside_sector(m, s, x, y):
                continue
            d = line_clearance(m, gates, open_mask, x, y)
            if d > bestd:
                bestd, best = d, (x, y)
    if best is not None and bestd >= CLEAR:
        return best
    return None


def gate_wait(kind: str) -> int:
    if kind == "door":
        return 40
    if kind == "lift":
        return 80
    return 16


def build_points(m: MapData, gates: dict[int, Gate], edges: list[Edge], start_xy: tuple[int, int]) -> list[Point]:
    pts = [Point(int(start_xy[0]), int(start_xy[1]))]
    open_mask = 0
    cur = find_sector(m, *start_xy)

    def fits(sector: int) -> bool:
        return interior(m, gates, open_mask, sector) is not None

    def leg_ok(a: Point, b: Point) -> bool:
        n = max(1, int(math.hypot(b.x - a.x, b.y - a.y) / 2))
        for k in range(n + 1):
            x = a.x + (b.x - a.x) * k / n
            y = a.y + (b.y - a.y) * k / n
            if sector_at(m, x, y) is None:
                return False
            if line_clearance(m, gates, open_mask, x, y) < CLEAR:
                return False
        return True

    def far(a: Point, b: Point) -> bool:
        return (a.x - b.x) ** 2 + (a.y - b.y) ** 2 > 32 * 32

    def append(p: Point) -> None:
        if p.x == pts[-1].x and p.y == pts[-1].y:
            return
        if leg_ok(pts[-1], p) and not far(pts[-1], p):
            pts.append(p)
            return
        s = sector_at(m, pts[-1].x, pts[-1].y)
        if s is not None and s == sector_at(m, p.x, p.y):
            try:
                path = local_path_step(m, s, (pts[-1].x, pts[-1].y), (p.x, p.y), gates, open_mask, 8)
            except RouteError:
                path = None
            if path is not None:
                qs = [Point(q[0], q[1]) for q in path[1:]]
                if qs:
                    qs[-1] = p
                j = 0
                while j < len(qs):
                    best = j
                    for k in range(len(qs) - 1, j - 1, -1):
                        if leg_ok(pts[-1], qs[k]) and not far(pts[-1], qs[k]):
                            best = k
                            break
                    pts.append(qs[best])
                    j = best + 1
                return
        path = global_path(m, gates, open_mask, (pts[-1].x, pts[-1].y), (p.x, p.y), 8)
        qs = [Point(q[0], q[1]) for q in path[1:]]
        if qs:
            qs[-1] = p
        j = 0
        while j < len(qs):
            best = j
            for k in range(len(qs) - 1, j - 1, -1):
                if leg_ok(pts[-1], qs[k]) and not far(pts[-1], qs[k]):
                    best = k
                    break
            pts.append(qs[best])
            j = best + 1
        return

    seen_key_sector = False
    i = 0
    while i < len(edges):
        e = edges[i]
        if e.action in ("use", "fire"):
            if e.bits and (open_mask & e.bits) == e.bits:
                i += 1
                continue
            ap = None
            try:
                ap = approach(m, gates, open_mask, e.line, e.src)
            except RouteError:
                pass
            if ap is None:
                mx, my = line_mid(m, e.line)
                nx, ny = normal_into(m, e.line, e.src if e.src in front_back(m, e.line) else front_back(m, e.line)[0])
                candidates = []
                for sign in (1, -1):
                    for dist in (16, 20, 24, 32, 40, 48, 56, 60):
                        for tangent in (0, 8, -8, 16, -16):
                            tx, ty = -ny, nx
                            x = int(mx + sign * nx * dist + tx * tangent)
                            y = int(my + sign * ny * dist + ty * tangent)
                            ss = sector_at(m, x, y)
                            if ss is None:
                                continue
                            gg = gates.get(ss)
                            if gg is not None and not (open_mask & gg.bit):
                                continue
                            if line_clearance(m, gates, open_mask, x, y) < CLEAR:
                                continue
                            candidates.append((math.hypot(x - pts[-1].x, y - pts[-1].y), x, y))
                candidates.sort()
                for _, x, y in candidates:
                    try:
                        append(Point(x, y))
                    except RouteError:
                        continue
                    ap = (x, y)
                    break
                if ap is None:
                    raise RouteError(f"no usable action point for line {e.line}")
            g = gates.get(e.src)
            # The target is the back side for an untagged door; use its kind.
            target = m.sidedefs[m.linedefs[e.line].left].sector if m.linedefs[e.line].tag == 0 else None
            kind = gates[target].kind if target in gates else "door"
            pts_ap = Point(ap[0], ap[1], ACT_FIRE if e.action == "fire" else ACT_USE,
                           e.line, angle_to(m, e.line, *ap), gate_wait(kind), e.bits)
            if pts_ap.x == pts[-1].x and pts_ap.y == pts[-1].y:
                pts[-1] = pts_ap
            else:
                append(pts_ap)
            open_mask |= e.bits
            nxt = edges[i + 1] if i + 1 < len(edges) else None
            if nxt is not None and nxt.action is None and nxt.line == e.line:
                lp = landing(m, gates, open_mask, e.line, nxt.dst)
                if line_clearance(m, gates, open_mask, lp[0], lp[1]) >= CLEAR:
                    append(Point(lp[0], lp[1]))
                    cur = nxt.dst
                    i += 1
            i += 1
            continue
        if e.action == "cross":
            ap = approach(m, gates, open_mask, e.line, e.src)
            append(Point(ap[0], ap[1], ACT_CROSS, e.line, angle_to(m, e.line, *ap), 0, e.bits))
            open_mask |= e.bits
            lp = landing(m, gates, open_mask, e.line, e.dst)
            if line_clearance(m, gates, open_mask, lp[0], lp[1]) >= CLEAR:
                g = gates.get(e.dst)
                w = gate_wait(g.kind) if g is not None and (open_mask & g.bit) else 0
                append(Point(lp[0], lp[1], ACT_WAIT if w else ACT_MOVE, 0, 0, w))
            cur = e.dst
            i += 1
            continue
        if fits(e.src):
            try:
                ap = approach(m, gates, open_mask, e.line, e.src)
            except RouteError:
                ap = None
            if ap is not None and sector_at(m, ap[0], ap[1]) == e.src:
                append(Point(ap[0], ap[1]))
        lp = landing(m, gates, open_mask, e.line, e.dst)
        if line_clearance(m, gates, open_mask, lp[0], lp[1]) >= CLEAR:
            append(Point(lp[0], lp[1]))
        cur = e.dst
        if not seen_key_sector and sector_keys(m, cur):
            seen_key_sector = True
            for t in m.things:
                if t.kind in KEY_BITS and find_sector(m, t.x, t.y) == cur:
                    append(Point(t.x, t.y))
                    break
        i += 1

    exit_line = None
    exit_sector = None
    for li, line in enumerate(m.linedefs):
        if line.special == 11 and line.right != 0xFFFF:
            fs = m.sidedefs[line.right].sector
            if fs == cur:
                exit_line, exit_sector = li, fs
                break
    if exit_line is None:
        raise RouteError(f"no exit switch in final sector {cur}")
    mx, my = line_mid(m, exit_line)
    nx, ny = normal_into(m, exit_line, exit_sector)
    ex = ey = None
    for d in (48, 40, 32, 24, 20):
        x, y = int(mx + nx * d), int(my + ny * d)
        if sector_at(m, x, y) == exit_sector:
            ex, ey = x, y
            break
    if ex is None:
        raise RouteError("no exit approach point")
    append(Point(ex, ey, ACT_EXIT, exit_line, angle_to(m, exit_line, ex, ey), 0))
    for j in range(1, len(pts)):
        if pts[j].action == ACT_MOVE:
            dx = pts[j].x - pts[j - 1].x
            dy = pts[j].y - pts[j - 1].y
            pts[j].angle = int(round(math.atan2(dy, dx) * 4096 / (2 * math.pi))) & 4095
    return pts


def validate(m: MapData, gates: dict[int, Gate], pts: list[Point]) -> None:
    for p in pts:
        if p.action in (ACT_USE, ACT_FIRE, ACT_CROSS, ACT_EXIT):
            if p.arg >= len(m.linedefs):
                raise RouteError(f"action {p.action} at {p.x},{p.y} has bad line {p.arg}")
            line = m.linedefs[p.arg]
            v1 = m.vertexes[line.v1]
            v2 = m.vertexes[line.v2]
            if point_seg_dist2(p.x, p.y, v1.x, v1.y, v2.x, v2.y) > 64 * 64:
                raise RouteError(f"action {p.action} at {p.x},{p.y} is too far from line {p.arg}")
            if p.action == ACT_EXIT and line.special != 11:
                raise RouteError(f"exit action points at line {p.arg} special {line.special}")
    open_mask = 0
    keys = sector_keys(m, find_sector(m, pts[0].x, pts[0].y))
    prev_sector = find_sector(m, pts[0].x, pts[0].y)
    for i in range(len(pts) - 1):
        a, b = pts[i], pts[i + 1]
        if a.action in (ACT_USE, ACT_FIRE, ACT_CROSS):
            open_mask |= a.bits
        n = max(1, int(math.hypot(b.x - a.x, b.y - a.y) / 2))
        for k in range(n + 1):
            x = a.x + (b.x - a.x) * k / n
            y = a.y + (b.y - a.y) * k / n
            s = sector_at(m, x, y)
            if s is None:
                raise RouteError(f"leg {i} leaves sectors at ({x:.1f},{y:.1f})")
            if line_clearance(m, gates, open_mask, x, y) < CLEAR:
                raise RouteError(f"leg {i} clearance at ({x:.1f},{y:.1f})")
            keys |= sector_keys(m, s)
            g = gates.get(s)
            if g is not None and not (open_mask & g.bit):
                raise RouteError(f"leg {i} enters closed gate sector {s} at ({x:.1f},{y:.1f})")
            if s != prev_sector:
                fa, ca = dynamic_height(m, gates, prev_sector, open_mask)
                fb, cb = dynamic_height(m, gates, s, open_mask)
                ga = gates.get(prev_sector)
                gb = gates.get(s)
                lift_transition = (
                    (ga is not None and ga.kind == "lift" and (open_mask & ga.bit))
                    or (gb is not None and gb.kind == "lift" and (open_mask & gb.bit))
                )
                if abs(fb - fa) > STEP_HEIGHT and not lift_transition:
                    raise RouteError(f"leg {i} step {fa}->{fb} at sector {s}")
                prev_sector = s
            if k % 2 == 0:
                if line_clearance(m, gates, open_mask, x, y) < CLEAR:
                    raise RouteError(f"leg {i} clearance at ({x:.1f},{y:.1f})")
    if pts[-1].action != ACT_EXIT:
        raise RouteError("route does not end at an exit switch")


def chunks(values: list[int], n: int = 64) -> list[list[int]]:
    return [values[i:i + n] for i in range(0, len(values), n)]


def emit(routes: dict[int, list[Point]], out: Path) -> None:
    lines = ["// Generated by tools/route.py; do not edit."]
    for mi, pts in routes.items():
        for field, values in (("X", [p.x for p in pts]), ("Y", [p.y for p in pts]),
                              ("A", [p.action for p in pts]), ("G", [p.arg for p in pts]),
                              ("N", [p.angle for p in pts]), ("W", [p.wait for p in pts])):
            for ci, chunk in enumerate(chunks(values)):
                name = f"R{field}{mi}_{ci}"
                ty = "u8" if field == "A" else "u16" if field in ("G", "N", "W") else "i32"
                lines.append(f"static {name}: {ty}[{len(chunk)}] = [")
                lines.extend(f"    {v}," for v in chunk[:-1])
                lines.append(f"    {chunk[-1]}")
                lines.append("];")
        for field in ("X", "Y", "A", "G", "N", "W"):
            ty = "u8" if field == "A" else "u16" if field in ("G", "N", "W") else "i32"
            lines.append(f"fn {field}{mi}(i: u32) -> {ty} {{")
            for ci, chunk in enumerate(chunks([getattr(p, {"X": "x", "Y": "y", "A": "action", "G": "arg", "N": "angle", "W": "wait"}[field]) for p in pts])):
                hi = min(len(pts), (ci + 1) * 64)
                lines.append(f"    if i < {hi}u32 {{ return R{field}{mi}_{ci}[i - {ci * 64}u32]; }}")
            lines.append("    return 0;")
            lines.append("}")
    lines.append("pub fn count(map_index: u32) -> u32 { if map_index == 0u32 { return %d; } return %d; }" % (len(routes[0]), len(routes[1])))
    lines.append("pub fn x(map_index: u32, i: u32) -> i32 { if map_index == 0u32 { return X0(i); } return X1(i); }")
    lines.append("pub fn y(map_index: u32, i: u32) -> i32 { if map_index == 0u32 { return Y0(i); } return Y1(i); }")
    lines.append("pub fn action(map_index: u32, i: u32) -> u8 { if map_index == 0u32 { return A0(i); } return A1(i); }")
    lines.append("pub fn arg(map_index: u32, i: u32) -> u16 { if map_index == 0u32 { return G0(i); } return G1(i); }")
    lines.append("pub fn angle(map_index: u32, i: u32) -> u16 { if map_index == 0u32 { return N0(i); } return N1(i); }")
    lines.append("pub fn wait(map_index: u32, i: u32) -> u16 { if map_index == 0u32 { return W0(i); } return W1(i); }")
    lines.append("pub fn key_index(map_index: u32) -> u32 { return 0; }")
    lines.append("pub fn radius() -> i32 { return 16; }")
    out.write_text("\n".join(lines) + "\n")


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--wad", type=Path, default=Path("/tmp/wadpkg/usr/share/games/doom/doom1.wad"))
    ap.add_argument("--out", type=Path, default=Path("examples/doom/src/route.luch"))
    ap.add_argument("--radius", type=int, default=PLAYER_RADIUS)
    ap.add_argument("--check", action="store_true")
    args = ap.parse_args()
    if args.radius != PLAYER_RADIUS:
        raise SystemExit(f"only radius {PLAYER_RADIUS} is supported")
    w = Wad.from_path(args.wad)
    routes = {}
    for mi, name in enumerate(("E1M1", "E1M2")):
        m = parse_map(w, name)
        thing = next(t for t in m.things if t.kind == 1)
        edges, gates = solve(m, (thing.x, thing.y))
        pts = build_points(m, gates, edges, (thing.x, thing.y))
        validate(m, gates, pts)
        print(f"{name}: {len(pts)} waypoints, {len(edges)} steps, {len(gates)} gates")
        routes[mi] = pts
    if args.check:
        print(f"checked {args.out}")
        return
    emit(routes, args.out)
    print(f"wrote {args.out}")


if __name__ == "__main__":
    main()
