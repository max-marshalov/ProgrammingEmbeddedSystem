#!/usr/bin/env python3
"""Dynamic-counter and repeatability checks for the Doom TCG profiler."""

from __future__ import annotations

import argparse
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
        cls.temp = tempfile.TemporaryDirectory(prefix="doom-tcg-test-")
        cls.root = Path(cls.temp.name)
        cls.args = argparse.Namespace(
            compiler=REPO / "compiler/dist/linux/luch/bin/luch",
            qemu=Path("/usr/bin/qemu-system-arm"),
            llvm_bin=Path("/usr/bin"),
            addr2line=Path("/usr/bin/llvm-addr2line"),
            cc="cc",
            assets=DOOM / "assets/doom_assets.bin",
            timeout=60.0,
        )
        cls.plugin = qemu_perf.build_plugin(cls.args, cls.root)
        cls.binary, cls.elf = qemu_perf.build_probe(cls.args, "probe_render", cls.root)

    @classmethod
    def tearDownClass(cls):
        cls.temp.cleanup()

    def profile(self, name: str, repeat: int):
        work = self.root / name
        work.mkdir()
        return qemu_perf.render_scene(
            self.args, self.binary, self.elf, self.plugin,
            qemu_perf.CAMERAS[0], repeat, work)

    def test_dynamic_counts_are_repeatable_and_grow_with_render_work(self):
        first = self.profile("first", 1)
        repeated = self.profile("repeated", 1)
        doubled = self.profile("doubled", 2)
        self.assertEqual(first, repeated)
        self.assertEqual(first["frame_sha256"], doubled["frame_sha256"])
        for key in ("instructions", "blocks", "loads", "stores"):
            with self.subTest(counter=key):
                self.assertGreater(doubled[key], first[key], key)
        self.assertGreater(first["instructions"], first["translated_blocks"])


if __name__ == "__main__":
    unittest.main()
