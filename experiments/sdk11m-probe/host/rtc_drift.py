#!/usr/bin/env python3
"""Summarize the 19_rtc_drift UART log.

Each DRIFT line contains the DWT cycle interval between two RTC
second-register transitions. The RTC rate relative to the CPU clock is
therefore clock_hz / mean_interval.
"""

from __future__ import annotations

import re
import statistics
import sys


def main() -> int:
    if len(sys.argv) != 2:
        print(f"usage: {sys.argv[0]} <uart-log>", file=sys.stderr)
        return 2

    text = open(sys.argv[1], "r", encoding="utf-8", errors="replace").read()
    hz_match = re.search(r"DRIFT start hz=(\d+)", text)
    hz = int(hz_match.group(1)) if hz_match else 168_000_000

    deltas = [int(m) for m in re.findall(r"DRIFT seq=\d+ delta=(\d+)", text)]
    # A missed second produces roughly twice the nominal interval. Keep
    # the normal 1-second windows only; report how many were filtered.
    normal = [d for d in deltas if 0.5 * hz <= d <= 1.5 * hz]
    rejected = len(deltas) - len(normal)
    if not normal:
        print("no valid DRIFT intervals")
        return 1

    mean = statistics.fmean(normal)
    stdev = statistics.stdev(normal) if len(normal) > 1 else 0.0
    rtc_ppm = (hz / mean - 1.0) * 1e6
    cpu_ppm = (mean / hz - 1.0) * 1e6
    sec_per_day = rtc_ppm * 86400.0 / 1e6
    mean_err_ppm = (stdev / (len(normal) ** 0.5) / mean) * 1e6

    print(f"file: {sys.argv[1]}")
    print(f"clock_hz: {hz}")
    print(f"intervals: {len(normal)} (rejected {rejected})")
    print(f"mean_cycles: {mean:.1f}")
    print(f"stdev_cycles: {stdev:.1f}")
    print(f"rtc_ppm: {rtc_ppm:+.1f}  (positive = RTC fast)")
    print(f"cpu_cycles_ppm: {cpu_ppm:+.1f}")
    print(f"seconds_per_day: {sec_per_day:+.2f}")
    print(f"mean_standard_error_ppm: {mean_err_ppm:.1f}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
