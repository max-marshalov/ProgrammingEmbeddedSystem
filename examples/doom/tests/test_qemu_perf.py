#!/usr/bin/env python3
"""Dynamic-counter, stream and report-contract checks for the Doom profiler."""

from __future__ import annotations

import argparse
import json
import shutil
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

DOOM = Path(__file__).resolve().parents[1]
REPO = DOOM.parents[1]
sys.path.insert(0, str(DOOM / "tools"))
import qemu_perf  # noqa: E402


class TcgProfilerTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.args = argparse.Namespace(
            compiler=REPO / "compiler/dist/linux/luch/bin/luch",
            qemu=Path("/usr/bin/qemu-system-arm"),
            llvm_bin=Path("/usr/bin"),
            addr2line=Path("/usr/bin/llvm-addr2line"),
            cc="cc",
            assets=DOOM / "assets/doom_assets.bin",
            timeout=60.0,
        )
        missing = [str(path) for path in (
            cls.args.compiler, cls.args.qemu, cls.args.addr2line, cls.args.assets)
            if not path.exists()]
        missing.extend(tool for tool in ("cc", "pkg-config")
                       if shutil.which(tool) is None)
        if missing:
            raise unittest.SkipTest("missing profiler prerequisites: " + ", ".join(missing))
        glib = subprocess.run(["pkg-config", "--exists", "glib-2.0"],
                              capture_output=True)
        if glib.returncode != 0:
            raise unittest.SkipTest("missing profiler prerequisite: glib-2.0")

        cls.temp = tempfile.TemporaryDirectory(prefix="doom-tcg-test-")
        cls.addClassCleanup(cls.temp.cleanup)
        cls.root = Path(cls.temp.name)
        cls.plugin = qemu_perf.build_plugin(cls.args, cls.root)
        cls.render_binary, cls.render_elf = qemu_perf.build_probe(
            cls.args, "probe_render", cls.root)
        cls.stream_binary, cls.stream_elf = qemu_perf.build_probe(
            cls.args, "probe_stream", cls.root)

    def profile(self, name: str, repeat: int):
        work = self.root / name
        work.mkdir()
        return qemu_perf.render_scene(
            self.args, self.render_binary, self.render_elf, self.plugin,
            qemu_perf.CAMERAS[0], repeat, work)

    def stream(self, name: str, frames: int):
        work = self.root / name
        work.mkdir()
        return qemu_perf.stream_scene(
            self.args, self.stream_binary, self.stream_elf, self.plugin,
            frames, work)

    def assert_report_contract(self, scene: dict):
        self.assertEqual(scene["schema"], "tcg-perf-v1")
        for key in qemu_perf.COUNTERS:
            self.assertIs(type(scene[key]), int)
            self.assertGreaterEqual(scene[key], 0)
        self.assertIsInstance(scene["hot_blocks"], list)
        self.assertTrue(scene["hot_blocks"])
        self.assertTrue(any(block["function"] != "??" for block in scene["hot_blocks"]))
        self.assertTrue(any(block["location"] != "??:0" for block in scene["hot_blocks"]))

    def test_dynamic_counts_are_repeatable_and_grow_with_render_work(self):
        first = self.profile("render-first", 1)
        repeated = self.profile("render-repeated", 1)
        doubled = self.profile("render-doubled", 2)
        self.assertEqual(first, repeated)
        self.assertEqual(first["frame_sha256"], doubled["frame_sha256"])
        self.assert_report_contract(first)
        for key in ("instructions", "blocks", "loads", "stores"):
            with self.subTest(counter=key):
                self.assertGreater(doubled[key], first[key], key)
        self.assertGreater(first["instructions"], first["translated_blocks"])

    def test_stream_limit_is_repeatable_and_bounds_guest_work(self):
        first = self.stream("stream-first", 1)
        repeated = self.stream("stream-repeated", 1)
        doubled = self.stream("stream-doubled", 2)
        self.assertEqual(first, repeated)
        self.assert_report_contract(first)
        self.assertEqual(first["diagnostics"]["map_index"], 0)
        self.assertEqual(first["diagnostics"]["route_index"], 1)
        self.assertEqual(first["diagnostics"]["done"], 0)
        self.assertLess(first["instructions"], 20_000_000)
        for key in ("instructions", "blocks", "loads", "stores"):
            with self.subTest(counter=key):
                self.assertGreater(doubled[key], first[key], key)

    def test_stale_report_is_not_reused(self):
        work = self.root / "stream-stale"
        work.mkdir()
        (work / "tcg.json").write_text(json.dumps({
            "schema": "tcg-perf-v1",
            **{key: 1 for key in qemu_perf.COUNTERS},
            "hot_blocks": [],
        }))
        scene = qemu_perf.stream_scene(
            self.args, self.stream_binary, self.stream_elf, self.plugin, 1, work)
        self.assertNotEqual(scene["instructions"], 1)
        self.assertGreater(scene["instructions"], 1)

    def test_checked_timeout_reports_command(self):
        with self.assertRaisesRegex(RuntimeError, "command timed out"):
            qemu_perf.checked(
                [sys.executable, "-c", "import time; time.sleep(1)"], timeout=0.01)

    def test_report_validation_rejects_missing_schema_and_counters(self):
        work = self.root / "invalid-report"
        work.mkdir()
        report_path = work / "tcg.json"
        report_path.write_text("{}")
        with self.assertRaisesRegex(RuntimeError, "schema"):
            qemu_perf.load_report(report_path, self.args.addr2line, self.render_elf)
        report_path.write_text(json.dumps({
            "schema": "tcg-perf-v1", "hot_blocks": [],
        }))
        with self.assertRaisesRegex(RuntimeError, "instructions"):
            qemu_perf.load_report(report_path, self.args.addr2line, self.render_elf)

    def test_dump_unpack_rejects_truncated_data(self):
        with self.assertRaisesRegex(RuntimeError, "expected 20"):
            qemu_perf.unpack_exact("<5I", b"\0" * 16, "diagnostics")


if __name__ == "__main__":
    unittest.main()
