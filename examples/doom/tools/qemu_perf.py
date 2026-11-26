#!/usr/bin/env python3
"""Profile deterministic Doom workloads with QEMU TCG dynamic counters."""

from __future__ import annotations

import argparse
import hashlib
import json
import shlex
import struct
import subprocess
import sys
from pathlib import Path

DOOM = Path(__file__).resolve().parents[1]
REPO = DOOM.parents[1]
QEMU_PROBE = REPO / "compiler/runtime/tests/qemu_probe.py"
CAMERAS = [
    ("E1M1 spawn", 1056, -3616, 1024, 0),
    ("E1M1 room", 2912, -3300, 1024, 0),
    ("E1M2 spawn", -32, -240, 1024, 1),
    ("E1M2 room", 0, 400, 2048, 1),
]


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def checked(command: list[str], *, capture: bool = True) -> subprocess.CompletedProcess:
    return subprocess.run(command, check=True, text=True, capture_output=capture)


def build_plugin(args: argparse.Namespace, build_dir: Path) -> Path:
    plugin = build_dir / "tcg_perf.so"
    cflags = shlex.split(subprocess.check_output(
        ["pkg-config", "--cflags", "glib-2.0"], text=True))
    checked([
        args.cc, "-std=c11", "-O2", "-fPIC", "-shared", "-fvisibility=hidden",
        "-Wall", "-Wextra", "-Werror", *cflags,
        str(DOOM / "tools/tcg_perf.c"), "-o", str(plugin),
    ])
    return plugin


def build_probe(args: argparse.Namespace, feature: str, build_dir: Path) -> tuple[Path, Path]:
    binary = build_dir / f"{feature}.bin"
    checked([
        str(args.compiler), str(DOOM / "src/main.luch"),
        "--profile", "qemu", "--feature", "probe", "--feature", feature,
        "--llvm-bin", str(args.llvm_bin), "-o", str(binary),
    ])
    return binary, binary.with_suffix(".elf")


def symbolize(addr2line: Path, elf: Path, blocks: list[dict]) -> list[dict]:
    if not blocks:
        return []
    addresses = [block["pc"] for block in blocks]
    output = subprocess.check_output(
        [str(addr2line), "-e", str(elf), "-f", "-C", *addresses], text=True)
    lines = output.splitlines()
    if len(lines) != len(addresses) * 2:
        raise RuntimeError("llvm-addr2line returned an unexpected number of lines")
    result = []
    for index, block in enumerate(blocks):
        function = lines[index * 2].strip()
        location = lines[index * 2 + 1].strip()
        result.append({
            **block,
            "function": function,
            "location": location,
        })
    return result


def run_profile(args: argparse.Namespace, binary: Path, elf: Path, plugin: Path,
                tape: Path, work_dir: Path, timeout: float) -> tuple[dict, bytes, bytes]:
    raw_report = work_dir / "tcg.json"
    frame = work_dir / "frame.bin"
    diagnostics = work_dir / "diagnostics.bin"
    command = [
        sys.executable, str(QEMU_PROBE),
        "--qemu", str(args.qemu), "--bin", str(binary), "--elf", str(elf),
        "--state", "2", "--timeout", str(timeout),
        "--load", f"0x08040000:{args.assets}",
        "--load", f"0x10000000:{tape}",
        "--qemu-arg=-plugin",
        f"--qemu-arg={plugin},output={raw_report}",
        "--dump", f"0x10008000:1024:{frame}",
        "--dump", "0x1000840C:4:" + str(work_dir / "sprites.bin"),
        "--dump", "0x10008460:20:" + str(diagnostics),
    ]
    result = checked(command)
    if not raw_report.exists():
        raise RuntimeError(f"QEMU plugin produced no report\n{result.stdout}{result.stderr}")
    report = json.loads(raw_report.read_text())
    if report.get("schema") != "tcg-perf-v1":
        raise RuntimeError(f"unexpected TCG report schema: {report.get('schema')!r}")
    report["hot_blocks"] = symbolize(args.addr2line, elf, report["hot_blocks"])
    return report, frame.read_bytes(), diagnostics.read_bytes()


def render_scene(args: argparse.Namespace, binary: Path, elf: Path, plugin: Path,
                 camera: tuple, repeat: int, work_dir: Path) -> dict:
    name, x, y, angle, map_index = camera
    tape = work_dir / "tape.bin"
    tape.write_bytes(struct.pack("<iiIII", x, y, angle, map_index, repeat))
    report, frame, diagnostics = run_profile(
        args, binary, elf, plugin, tape, work_dir, args.timeout)
    sprites = struct.unpack("<I", (work_dir / "sprites.bin").read_bytes())[0]
    return {
        "name": name,
        "camera": {"x": x, "y": y, "angle": angle, "map": map_index},
        "repeat": repeat,
        "frame_sha256": hashlib.sha256(frame).hexdigest(),
        "sprite_pixels": sprites,
        "diagnostics_hex": diagnostics.hex(),
        **report,
    }


def stream_scene(args: argparse.Namespace, binary: Path, elf: Path, plugin: Path,
                 frames: int, work_dir: Path) -> dict:
    tape = work_dir / "tape.bin"
    tape.write_bytes(struct.pack("<I", frames))
    report, frame, diagnostics = run_profile(
        args, binary, elf, plugin, tape, work_dir, args.timeout)
    map_index, route_index, player_x, player_y, done = struct.unpack("<5I", diagnostics)
    return {
        "name": "E1M1->E1M2",
        "frames": frames,
        "frame_sha256": hashlib.sha256(frame).hexdigest(),
        "diagnostics": {
            "map_index": map_index,
            "route_index": route_index,
            "player_x_fixed": player_x,
            "player_y_fixed": player_y,
            "done": done,
        },
        **report,
    }


def image_record(path: Path) -> dict:
    return {"path": str(path.resolve()), "sha256": sha256(path)}


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--workload", required=True, choices=("render", "stream"))
    parser.add_argument("--compiler", type=Path,
                        default=REPO / "compiler/dist/linux/luch/bin/luch")
    parser.add_argument("--qemu", type=Path, default=Path("/usr/bin/qemu-system-arm"))
    parser.add_argument("--llvm-bin", type=Path, default=Path("/usr/bin"))
    parser.add_argument("--addr2line", type=Path, default=Path("/usr/bin/llvm-addr2line"))
    parser.add_argument("--cc", default="cc")
    parser.add_argument("--assets", type=Path, default=DOOM / "assets/doom_assets.bin")
    parser.add_argument("--repeat", type=int, default=4)
    parser.add_argument("--frames", type=int, default=16)
    parser.add_argument("--timeout", type=float, default=240.0)
    parser.add_argument("--build-dir", type=Path)
    parser.add_argument("--out", type=Path)
    args = parser.parse_args()
    if args.repeat <= 0:
        parser.error("--repeat must be positive")
    if not 1 <= args.frames < 4000:
        parser.error("--frames must be in 1..3999")
    for path in (args.compiler, args.qemu, args.assets, args.addr2line):
        if not path.exists():
            parser.error(f"missing tool or asset: {path}")

    label = args.workload
    build_dir = args.build_dir or DOOM / "build/qemu-perf" / label
    output = args.out or DOOM / "build/qemu-perf" / f"{label}.json"
    build_dir.mkdir(parents=True, exist_ok=True)
    output.parent.mkdir(parents=True, exist_ok=True)
    plugin = build_plugin(args, build_dir)
    feature = "probe_render" if label == "render" else "probe_stream"
    binary, elf = build_probe(args, feature, build_dir)

    scenes = []
    if label == "render":
        for index, camera in enumerate(CAMERAS):
            scene_dir = build_dir / f"scene-{index}"
            scene_dir.mkdir(exist_ok=True)
            scenes.append(render_scene(args, binary, elf, plugin, camera,
                                       args.repeat, scene_dir))
    else:
        scenes.append(stream_scene(args, binary, elf, plugin, args.frames, build_dir))

    qemu_version = subprocess.check_output([str(args.qemu), "--version"], text=True).splitlines()[0]
    report = {
        "schema": "doom-qemu-perf-v1",
        "workload": label,
        "tools": {
            "qemu": qemu_version,
            "compiler": image_record(args.compiler),
            "plugin": image_record(plugin),
            "addr2line": str(args.addr2line.resolve()),
        },
        "images": {
            "firmware": image_record(binary),
            "elf": image_record(elf),
            "assets": image_record(args.assets),
        },
        "scenes": scenes,
    }
    output.write_text(json.dumps(report, indent=2, sort_keys=True) + "\n")
    for scene in scenes:
        print(f"{scene['name']}: instructions={scene['instructions']} "
              f"blocks={scene['blocks']} loads={scene['loads']} stores={scene['stores']} "
              f"frame={scene['frame_sha256'][:16]}")
    print(f"report: {output}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
