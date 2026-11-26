#!/usr/bin/env python3
"""Capture Doom CCM diagnostics over OpenOCD without modifying flash."""

from __future__ import annotations

import argparse
import json
import math
import socket
import struct
import subprocess
import sys
import time
from datetime import datetime
from pathlib import Path

REPO = Path(__file__).resolve().parents[3]
DEFAULT_OPENOCD_CONFIG = (
    REPO / "experiments/sdk11m-probe/openocd/sdk11m-f427.cfg"
)
CCM_BASE = 0x10000000
CCM_SIZE = 0x8800
FRAME_BASE = 0x10008000
FRAME_SIZE = 1024
DIAG_BASE = 0x10008400
AUTO_BASE = 0x10008460
DWT_CYCCNT = 0xE0001004
CLOCK_HZ = 168_000_000
DEFAULT_CAPTURE_TIMEOUT = 450.0  # 4000 ticks / 10 FPS + 50 s margin.


def ccm_u32(data: bytes, address: int) -> int:
    offset = address - CCM_BASE
    if offset < 0 or offset + 4 > len(data):
        raise ValueError(f"CCM dump is too short for 0x{address:08x}")
    return struct.unpack_from("<I", data, offset)[0]


def write_capture_inputs(out: Path, auto: bool, map_index: int) -> None:
    # Entry reads the mode at byte 4 and the starting map at byte 8.
    tape = struct.pack("<III", 0, 0xA5 if auto else 0, map_index)
    (out / "tape.bin").write_bytes(tape)


def gdb_commands(mode: str, seconds: float, host: str, port: int) -> str:
    common = f"""set pagination off
set confirm off
set architecture armv7e-m
target extended-remote {host}:{port}
monitor halt
restore tape.bin binary 0x10000000
"""
    capture = """dump binary memory dwt.bin 0xE0001004 0xE0001008
dump binary memory ccm.bin 0x10000000 0x10008800
detach
quit
"""
    if mode == "manual":
        return (
            common
            + "monitor reset run\n"
            + f"shell sleep {seconds:.6f}\n"
            + "monitor halt\n"
            + capture
        )
    if mode != "autopilot":
        raise ValueError(f"unknown mode: {mode}")
    return (
        common
        + "watch *(unsigned int *)0x10008400\n"
        + "commands\n"
        + " silent\n"
        + " if *(unsigned int *)0x10008400 == 2\n"
        + capture
        + " end\n"
        + " continue\n"
        + "end\n"
        + "monitor reset run\n"
        + "continue\n"
    )


def fallback_capture_commands(host: str, port: int) -> str:
    return f"""set pagination off
set confirm off
target extended-remote {host}:{port}
monitor halt
dump binary memory dwt.bin 0xE0001004 0xE0001008
dump binary memory ccm.bin 0x10000000 0x10008800
detach
quit
"""


def port_open(host: str, port: int) -> bool:
    try:
        with socket.create_connection((host, port), timeout=0.2):
            return True
    except OSError:
        return False

def wait_for_openocd(
    process: subprocess.Popen[bytes], host: str, port: int, timeout: float
) -> None:
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        if process.poll() is not None:
            raise RuntimeError(f"OpenOCD exited with status {process.returncode}")
        if port_open(host, port):
            return
        time.sleep(0.1)
    raise TimeoutError(f"OpenOCD port {host}:{port} was not ready in {timeout}s")


def run_gdb(gdb: str, script: Path, out: Path, timeout: float) -> None:
    with (out / "gdb.log").open("wb") as log:
        subprocess.run(
            [gdb, "-q", "-nx", "-batch", "-x", str(script)],
            cwd=out,
            stdout=log,
            stderr=subprocess.STDOUT,
            check=True,
            timeout=timeout,
        )


def capture_after_timeout(gdb: str, out: Path, host: str, port: int) -> None:
    script = out / "gdb-timeout.gdb"
    script.write_text(fallback_capture_commands(host, port), encoding="utf-8")
    run_gdb(gdb, script, out, timeout=10.0)


def parse_capture(out: Path, mode: str) -> dict[str, object]:
    ccm = (out / "ccm.bin").read_bytes()
    dwt = (out / "dwt.bin").read_bytes()
    if len(ccm) != CCM_SIZE:
        raise ValueError(f"expected {CCM_SIZE} CCM bytes, got {len(ccm)}")
    if len(dwt) != 4:
        raise ValueError(f"expected 4 DWT bytes, got {len(dwt)}")

    cycles_low = struct.unpack("<I", dwt)[0]
    wraps = ccm_u32(ccm, DIAG_BASE + 0x40)
    elapsed_cycles = (wraps << 32) | cycles_low
    frames = ccm_u32(ccm, DIAG_BASE + 0x10)
    fps = frames * CLOCK_HZ / elapsed_cycles if elapsed_cycles else 0.0
    flush_cycles = ccm_u32(ccm, DIAG_BASE + 0x2C)
    state = ccm_u32(ccm, DIAG_BASE)

    result: dict[str, object] = {
        "mode": mode,
        "state": state,
        "error": ccm_u32(ccm, DIAG_BASE + 0x04),
        "ticks_ms_low": ccm_u32(ccm, DIAG_BASE + 0x08),
        "stage": ccm_u32(ccm, DIAG_BASE + 0x0C),
        "frames": frames,
        "elapsed_cycles": elapsed_cycles,
        "elapsed_seconds": elapsed_cycles / CLOCK_HZ,
        "fps": fps,
        "cycle_wraps": wraps,
        "i2c_nack": ccm_u32(ccm, DIAG_BASE + 0x14),
        "i2c_timeout": ccm_u32(ccm, DIAG_BASE + 0x18),
        "i2c_bus_error": ccm_u32(ccm, DIAG_BASE + 0x1C),
        "input_cycles": ccm_u32(ccm, DIAG_BASE + 0x20),
        "render_cycles": ccm_u32(ccm, DIAG_BASE + 0x24),
        "hud_cycles": ccm_u32(ccm, DIAG_BASE + 0x28),
        "flush_cycles": flush_cycles,
        "flush_ms": flush_cycles / (CLOCK_HZ / 1000.0),
        "total_cycles": ccm_u32(ccm, DIAG_BASE + 0x30),
        "last_input": ccm_u32(ccm, DIAG_BASE + 0x34),
        "i2c_speed_hz": ccm_u32(ccm, DIAG_BASE + 0x38),
        "last_i2c_error": ccm_u32(ccm, DIAG_BASE + 0x3C),
    }
    if mode == "autopilot":
        result.update(
            health=ccm_u32(ccm, AUTO_BASE),
            ammo=ccm_u32(ccm, AUTO_BASE + 0x04),
            keys=ccm_u32(ccm, AUTO_BASE + 0x08),
            completed=ccm_u32(ccm, AUTO_BASE + 0x0C),
            player_x=ccm_u32(ccm, AUTO_BASE + 0x10),
            player_y=ccm_u32(ccm, AUTO_BASE + 0x14),
            route_index=ccm_u32(ccm, AUTO_BASE + 0x18),
            route_done=ccm_u32(ccm, AUTO_BASE + 0x1C),
        )
    (out / "frame.bin").write_bytes(
        ccm[FRAME_BASE - CCM_BASE : FRAME_BASE - CCM_BASE + FRAME_SIZE]
    )
    (out / "capture.json").write_text(
        json.dumps(result, indent=2, sort_keys=True) + "\n", encoding="utf-8"
    )
    return result


def capture_exit_code(result: dict[str, object], mode: str) -> int:
    """Return zero only for a completed manual run or finished autopilot."""
    expected_state = 2 if mode == "autopilot" else 1
    if result["state"] != expected_state or result["error"] != 0:
        return 1
    if mode == "autopilot" and result["route_done"] != 1:
        return 1
    return 0


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--mode", choices=("manual", "autopilot"), required=True)
    parser.add_argument("--map", type=int, choices=(0, 1), default=0)
    parser.add_argument("--seconds", type=float, default=10.0)
    parser.add_argument("--timeout", type=float, default=DEFAULT_CAPTURE_TIMEOUT)
    parser.add_argument("--host", default="127.0.0.1")
    parser.add_argument("--port", type=int, default=3333)
    parser.add_argument("--openocd", default="openocd")
    parser.add_argument("--gdb", default="gdb")
    parser.add_argument("--config", type=Path, default=DEFAULT_OPENOCD_CONFIG)
    parser.add_argument(
        "--out",
        type=Path,
        default=Path("captures") / datetime.now().strftime("doom-%Y%m%d-%H%M%S"),
    )
    parser.add_argument(
        "--dry-run", action="store_true", help="write tape/GDB scripts only"
    )
    args = parser.parse_args(argv)

    if not math.isfinite(args.seconds) or args.seconds < 0:
        parser.error("--seconds must be a finite non-negative number")
    if not math.isfinite(args.timeout) or args.timeout <= 0:
        parser.error("--timeout must be a finite positive number")

    out = args.out.resolve()
    out.mkdir(parents=True, exist_ok=True)
    map_index = args.map if args.mode == "autopilot" else 0
    write_capture_inputs(out, args.mode == "autopilot", map_index)
    script = out / ("gdb-autopilot.gdb" if args.mode == "autopilot" else "gdb-manual.gdb")
    script.write_text(
        gdb_commands(args.mode, args.seconds, args.host, args.port),
        encoding="utf-8",
    )
    if args.dry_run:
        print(f"dry-run: {out}")
        return 0

    if not args.config.is_file():
        parser.error(f"OpenOCD config not found: {args.config}")
    if port_open(args.host, args.port):
        parser.error(f"GDB port {args.host}:{args.port} is already in use")

    process: subprocess.Popen[bytes] | None = None
    with (out / "openocd.log").open("wb") as log:
        try:
            process = subprocess.Popen(
                [
                    args.openocd,
                    "-f",
                    str(args.config),
                    "-c",
                    "adapter speed 500",
                ],
                cwd=out,
                stdout=log,
                stderr=subprocess.STDOUT,
            )
            wait_for_openocd(process, args.host, args.port, timeout=15.0)
            try:
                run_gdb(args.gdb, script, out, args.timeout)
            except subprocess.TimeoutExpired:
                capture_after_timeout(args.gdb, out, args.host, args.port)
                raise TimeoutError(
                    f"{args.mode} capture timed out after {args.timeout}s; "
                    "saved last visible CCM/DWT state"
                )
        finally:
            if process is not None and process.poll() is None:
                process.terminate()
                try:
                    process.wait(timeout=5.0)
                except subprocess.TimeoutExpired:
                    process.kill()
                    process.wait(timeout=5.0)

    result = parse_capture(out, args.mode)
    print(
        f"{args.mode}: state={result['state']} error={result['error']} "
        f"frames={result['frames']} fps={result['fps']:.2f} "
        f"flush_ms={result['flush_ms']:.2f} i2c_nack={result['i2c_nack']}"
    )
    print(f"capture: {out / 'capture.json'}")
    status = capture_exit_code(result, args.mode)
    if status:
        print(
            f"ERROR: {args.mode} capture did not satisfy the acceptance state",
            file=sys.stderr,
        )
    return status


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except (OSError, RuntimeError, TimeoutError, ValueError, subprocess.CalledProcessError) as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        raise SystemExit(1)
