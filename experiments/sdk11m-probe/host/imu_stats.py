#!/usr/bin/env python3
"""Mean/std of raw IMU vectors from 20_imu_id or 21_imu_stream logs."""

from __future__ import annotations

import re
import statistics
import sys

VECTOR_RE = re.compile(
    r"IMU (accel|gyro|mag)_raw=\((-?\d+),(-?\d+),(-?\d+)\)"
)


def main() -> int:
    if len(sys.argv) != 2:
        print(f"usage: {sys.argv[0]} <uart-log>", file=sys.stderr)
        return 2

    text = open(sys.argv[1], "r", encoding="utf-8", errors="replace").read()
    values: dict[str, list[tuple[int, int, int]]] = {
        "accel": [],
        "gyro": [],
        "mag": [],
    }
    for kind, x, y, z in VECTOR_RE.findall(text):
        values[kind].append((int(x), int(y), int(z)))

    if not any(values.values()):
        print("no IMU raw vectors")
        return 1

    for kind in ("accel", "gyro", "mag"):
        rows = values[kind]
        if not rows:
            continue
        print(f"{kind}: n={len(rows)}")
        for axis, index in (("x", 0), ("y", 1), ("z", 2)):
            data = [row[index] for row in rows]
            mean = statistics.fmean(data)
            stdev = statistics.stdev(data) if len(data) > 1 else 0.0
            print(f"  {axis}: mean={mean:+.1f} std={stdev:.1f} "
                  f"min={min(data)} max={max(data)}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
