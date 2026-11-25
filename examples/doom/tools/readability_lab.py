#!/usr/bin/env python3
"""Capture the same Doom scenes through readability variants.

Each variant is a small set of renderer parameters passed through the
`probe_render` tape. The tool compiles the probe once, runs every selected
scene through QEMU, writes 1x and 4x PNGs, and builds an HTML contact sheet
plus JSON/Markdown metrics. Generated files stay in `captures/` (ignored).
"""

from __future__ import annotations

import argparse
import html
import json
import tempfile
from pathlib import Path
from typing import NamedTuple

import capture_frames as cf


class Variant(NamedTuple):
    label: str
    view: cf.View
    description: str


VARIANTS = {
    "A-baseline": Variant(
        "A-baseline", cf.View(16, 16, 0, 0),
        "legacy renderer: Atkinson assets + Bayer 4x4 runtime dither",
    ),
    "B-no-wall-dither": Variant(
        "B-no-wall-dither", cf.View(1, 16, 0, 0),
        "textured walls use the 1-bit asset directly; no runtime Bayer",
    ),
    "C-flat-tones": Variant(
        "C-flat-tones", cf.View(3, 16, 0, 0),
        "B plus 5 quantized floor/ceiling tones on a 2x2 pattern",
    ),
    "D-contrast": Variant(
        "D-contrast", cf.View(6, 20, 0, 0),
        "flat tones plus contrast 1.25, no brightness offset",
    ),
    "E-fov90": Variant(
        "E-fov90", cf.View(14, 20, 0, 64),
        "H plus 90-degree horizontal FOV (focal 64)",
    ),
    "F-fov83": Variant(
        "F-fov83", cf.View(14, 20, 0, 72),
        "H plus ~83-degree horizontal FOV (focal 72)",
    ),
    "G-fov77": Variant(
        "G-fov77", cf.View(14, 20, 0, 80),
        "H plus ~77-degree horizontal FOV (focal 80)",
    ),
    "H-depth-bands": Variant(
        "H-depth-bands", cf.View(14, 20, 0, 0),
        "flat tones + contrast + distance-banded wall shading",
    ),
}


def edge_density(pixels: list[list[int]]) -> float:
    transitions = 0
    total = 0
    for y in range(cf.HEIGHT):
        row = pixels[y]
        for x in range(cf.WIDTH - 1):
            transitions += row[x] != row[x + 1]
            total += 1
    for y in range(cf.HEIGHT - 1):
        row = pixels[y]
        below = pixels[y + 1]
        for x in range(cf.WIDTH):
            transitions += row[x] != below[x]
            total += 1
    return transitions / total if total else 0.0


def capture_variant(
    args: argparse.Namespace,
    variant: Variant,
    scene_name: str,
    scene: cf.Scene,
    binary: Path,
    elf: Path,
    out_dir: Path,
    build_dir: Path,
) -> dict:
    stem = f"{variant.label}-{scene_name}".lower()
    frame = build_dir / f"{stem}.frame"
    cf.run_probe(args, binary, elf, build_dir, scene, frame, variant.view)
    pixels = cf.frame_pixels(frame.read_bytes())
    count, bbox = cf.stats(pixels)
    if count == 0:
        raise RuntimeError(f"{variant.label}/{scene_name}: empty frame")
    directory = out_dir / variant.label.lower()
    directory.mkdir(parents=True, exist_ok=True)
    cf.write_png(directory / f"{scene_name}-{args.scale}x.png", pixels, args.scale)
    if args.scale == 1:
        cf.write_png(directory / f"{scene_name}.png", pixels, 1)
    return {
        "variant": variant.label,
        "scene": scene_name,
        "white": count,
        "bbox": bbox,
        "edge_density": round(edge_density(pixels), 6),
    }


def write_html(path: Path, records: list[dict], scale: int) -> None:
    groups: dict[str, list[dict]] = {}
    for record in records:
        groups.setdefault(record["variant"], []).append(record)
    parts = [
        "<!doctype html>",
        "<meta charset=\"utf-8\">",
        "<title>Doom readability lab</title>",
        "<style>",
        "body{font:14px system-ui,sans-serif;margin:24px;background:#fafafa;color:#222}",
        "h1{margin:0 0 8px}h2{margin:28px 0 4px;font-size:16px}",
        "p.note{margin:0 0 12px;color:#555}",
        ".grid{display:flex;flex-wrap:wrap;gap:12px}",
        "figure{margin:0;background:#fff;border:1px solid #ddd;padding:8px}",
        f"figure img{{display:block;image-rendering:pixelated;width:{scale * cf.WIDTH}px;height:{scale * cf.HEIGHT}px}}",
        "figcaption{font-size:12px;color:#444;margin-top:4px}",
        "</style>",
        "<h1>Doom 128x64 readability lab</h1>",
        "<p class=\"note\">1x/4x capture; source of truth is the 128x64 1-bit QEMU frame. "
        "Click an image to open the 4x PNG.</p>",
    ]
    for label, entries in groups.items():
        variant = VARIANTS[label]
        parts.append(f"<h2>{html.escape(label)}</h2>")
        parts.append(f"<p class=\"note\">{html.escape(variant.description)}</p>")
        parts.append("<div class=\"grid\">")
        for record in entries:
            scene = record["scene"]
            src = f"{label.lower()}/{scene}-{scale}x.png"
            parts.append("<figure>")
            parts.append(f"<a href=\"{src}\"><img src=\"{src}\" alt=\"{label} {scene}\"></a>")
            parts.append(
                f"<figcaption>{scene}: white={record['white']}, "
                f"edges={record['edge_density']:.3f}</figcaption>"
            )
            parts.append("</figure>")
        parts.append("</div>")
    path.write_text("\n".join(parts) + "\n", encoding="utf-8")


def write_report(out_dir: Path, records: list[dict]) -> None:
    (out_dir / "report.json").write_text(
        json.dumps({"variants": {k: v._asdict() for k, v in VARIANTS.items()},
                    "records": records}, indent=2) + "\n",
        encoding="utf-8",
    )
    lines = [
        "# Doom readability lab",
        "",
        "| variant | scene | white | edge density |",
        "|---|---|---:|---:|",
    ]
    for record in records:
        lines.append(
            f"| {record['variant']} | {record['scene']} | {record['white']} | "
            f"{record['edge_density']:.3f} |"
        )
    (out_dir / "report.md").write_text("\n".join(lines) + "\n", encoding="utf-8")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--variant", action="append", choices=list(VARIANTS),
                        help="variant to capture (repeatable; default: all)")
    parser.add_argument("--scene", action="append", choices=list(cf.SCENES),
                        help="scene to capture (repeatable; default: all)")
    parser.add_argument("--out-dir", type=Path, default=cf.DEFAULT_OUT / "readability-lab")
    parser.add_argument("--scale", type=int, default=4,
                        help="contact-sheet PNG scale (default: 4)")
    parser.add_argument("--compiler", type=Path, default=cf.REPO / "compiler/dist/linux/luch/bin/luch")
    parser.add_argument("--llvm-bin", type=Path, default=Path("/usr/bin"))
    parser.add_argument("--qemu", type=Path, default=Path("/usr/bin/qemu-system-arm"))
    parser.add_argument("--asset", type=Path, default=cf.DOOM / "assets/doom_assets.bin")
    parser.add_argument("--probe", type=Path, default=cf.REPO / "compiler/runtime/tests/qemu_probe.py")
    args = parser.parse_args()
    if args.scale < 1:
        parser.error("--scale must be positive")

    for label, path in (("compiler", args.compiler), ("asset", args.asset),
                        ("qemu", args.qemu), ("probe", args.probe)):
        if not path.exists():
            raise SystemExit(f"missing {label}: {path}")

    selected_variants = args.variant or list(VARIANTS)
    selected_scenes = args.scene or list(cf.SCENES)
    args.out_dir.mkdir(parents=True, exist_ok=True)
    records: list[dict] = []

    with tempfile.TemporaryDirectory(prefix="doom-readability-") as tmp:
        build_dir = Path(tmp)
        binary, elf = cf.build_probe(args, build_dir)
        for label in selected_variants:
            variant = VARIANTS[label]
            for scene_name in selected_scenes:
                record = capture_variant(
                    args, variant, scene_name, cf.SCENES[scene_name],
                    binary, elf, args.out_dir, build_dir,
                )
                records.append(record)
                print(f"{label}/{scene_name}: white={record['white']} "
                      f"edges={record['edge_density']:.3f}")

    write_html(args.out_dir / "index.html", records, args.scale)
    write_report(args.out_dir, records)
    print(f"wrote {args.out_dir / 'index.html'}")
    print(f"wrote {args.out_dir / 'report.md'}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
