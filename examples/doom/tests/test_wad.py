"""Unit tests for the standalone Doom WAD reader."""

from __future__ import annotations

from pathlib import Path
import struct
import sys
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "tools"))

from wad import Wad, WadError  # noqa: E402

REAL_WAD_CANDIDATES = (
    Path("/tmp/wadpkg/usr/share/games/doom/doom1.wad"),
    Path("/tmp/doom1.wad"),
    ROOT / "assets" / "doom1.wad",
)


def build_wad(lumps: list[tuple[str, bytes]]) -> bytes:
    directory_offset = 12
    payload_offset = directory_offset + 16 * len(lumps)
    directory = bytearray()
    payload = bytearray()
    for name, data in lumps:
        raw_name = name.encode("ascii")
        if len(raw_name) > 8:
            raise ValueError("lump name too long")
        directory += struct.pack(
            "<ii8s", payload_offset + len(payload), len(data), raw_name
        )
        payload += data
    return b"IWAD" + struct.pack("<ii", len(lumps), directory_offset) + directory + payload


class WadSyntheticTest(unittest.TestCase):
    def test_lump_directory_and_read(self) -> None:
        data = build_wad([("THING", b"abc"), ("EMPTY", b"")])
        wad = Wad(data)
        self.assertEqual(wad.magic, "IWAD")
        self.assertEqual(len(wad.lumps), 2)
        self.assertEqual(wad.lump("THING"), b"abc")
        self.assertEqual(wad.lump("EMPTY"), b"")

    def test_rejects_bad_magic(self) -> None:
        with self.assertRaises(WadError):
            Wad(b"XXXX" + struct.pack("<ii", 0, 12))

    def test_rejects_truncated_directory(self) -> None:
        with self.assertRaises(WadError):
            Wad(b"IWAD" + struct.pack("<ii", 2, 12) + b"\0" * 16)

    def test_map_lump_order(self) -> None:
        names = (
            "THINGS",
            "LINEDEFS",
            "SIDEDEFS",
            "VERTEXES",
            "SEGS",
            "SSECTORS",
            "NODES",
            "SECTORS",
            "REJECT",
            "BLOCKMAP",
        )
        data = build_wad([("E1M1", b"")] + [(name, b"") for name in names])
        wad = Wad(data)
        self.assertEqual(wad.map_counts("E1M1")["things"], 0)
        self.assertEqual(set(wad.map_lumps("E1M1")), set(names))


@unittest.skipUnless(
    any(path.exists() for path in REAL_WAD_CANDIDATES),
    "DOOM1.WAD not present; run tools/fetch_wad.py",
)
class WadRealTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls.wad = Wad.from_path(next(path for path in REAL_WAD_CANDIDATES if path.exists()))

    def test_e1m1_counts(self) -> None:
        counts = self.wad.map_counts("E1M1")
        self.assertEqual(counts["things"], 138)
        self.assertEqual(counts["linedefs"], 475)
        self.assertEqual(counts["sidedefs"], 648)
        self.assertEqual(counts["vertexes"], 467)
        self.assertEqual(counts["segs"], 732)
        self.assertEqual(counts["ssectors"], 237)
        self.assertEqual(counts["nodes"], 236)
        self.assertEqual(counts["sectors"], 85)

    def test_e1m2_counts(self) -> None:
        counts = self.wad.map_counts("E1M2")
        self.assertEqual(counts["things"], 262)
        self.assertEqual(counts["linedefs"], 1033)
        self.assertEqual(counts["sidedefs"], 1323)
        self.assertEqual(counts["vertexes"], 942)
        self.assertEqual(counts["segs"], 1463)
        self.assertEqual(counts["ssectors"], 448)
        self.assertEqual(counts["nodes"], 447)
        self.assertEqual(counts["sectors"], 200)

    def test_texture_names(self) -> None:
        names = self.wad.texture_names()
        self.assertIn("STARTAN3", names)
        self.assertIn("BROWN1", names)


if __name__ == "__main__":
    unittest.main()
