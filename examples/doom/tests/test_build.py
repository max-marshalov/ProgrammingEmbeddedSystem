"""Validate the generated doom_assets.bin container and its tables."""

from __future__ import annotations

from pathlib import Path
import struct
import sys
import unittest

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "tools"))

from build import BUDGET, HEADER_SIZE, MAGIC, VERSION, build  # noqa: E402

WAD = Path("/tmp/wadpkg/usr/share/games/doom/doom1.wad")


@unittest.skipUnless(WAD.exists(), "DOOM1.WAD not present; run tools/fetch_wad.py")
class AssetImageTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls.data, cls.manifest, cls.report = build(WAD)

    def test_header(self) -> None:
        magic, version, header_size, maps, textures, flats, sprites = struct.unpack_from(
            "<4sHHHHHH", self.data, 0
        )
        self.assertEqual(magic, MAGIC)
        self.assertEqual(version, VERSION)
        self.assertEqual(header_size, HEADER_SIZE)
        self.assertEqual((maps, textures, flats, sprites), (2, 65, 34, 483))
        total_size = struct.unpack_from("<I", self.data, 36)[0]
        self.assertEqual(total_size, len(self.data))
        self.assertLessEqual(len(self.data), BUDGET)

    def test_map_table(self) -> None:
        map_table = struct.unpack_from("<I", self.data, 32)[0]
        for index, name in enumerate(("E1M1", "E1M2")):
            entry = struct.unpack_from("<H9H9I", self.data, map_table + index * 56)
            self.assertEqual(entry[0], index + 1)
            self.assertEqual(entry[1], 138 if index == 0 else 262)
            self.assertEqual(entry[2], 475 if index == 0 else 1033)
            self.assertEqual(entry[3], 648 if index == 0 else 1323)
            self.assertEqual(entry[4], 467 if index == 0 else 942)
            self.assertEqual(entry[5], 732 if index == 0 else 1463)
            self.assertEqual(entry[6], 237 if index == 0 else 448)
            self.assertEqual(entry[7], 236 if index == 0 else 447)
            self.assertEqual(entry[8], 85 if index == 0 else 200)
            for offset in entry[10:19]:
                self.assertLessEqual(offset, len(self.data))
            self.assertEqual(entry[10] % 4, 0)

    def test_texture_table_and_data(self) -> None:
        table = struct.unpack_from("<I", self.data, 20)[0]
        count = struct.unpack_from("<H", self.data, 10)[0]
        names = {item["name"] for item in self.manifest["textures"]}
        self.assertIn("STARTAN3", names)
        self.assertIn("SKY1", names)
        for i in range(count):
            _hash, width, height, offset, col_bytes, _flags = struct.unpack_from(
                "<IHHIHH", self.data, table + i * 16
            )
            self.assertGreater(width, 0)
            self.assertGreater(height, 0)
            self.assertEqual(col_bytes, (height + 7) // 8)
            self.assertLessEqual(offset + width * col_bytes, len(self.data))

    def test_flat_table_and_data(self) -> None:
        table = struct.unpack_from("<I", self.data, 24)[0]
        count = struct.unpack_from("<H", self.data, 12)[0]
        names = {item["name"] for item in self.manifest["flats"]}
        self.assertIn("FLOOR4_8", names)
        self.assertNotIn("F_SKY1", names)
        for i in range(count):
            _hash, width, height, offset = struct.unpack_from("<IHHI", self.data, table + i * 12)
            self.assertEqual((width, height), (64, 64))
            self.assertLessEqual(offset + 512, len(self.data))

    def test_sprite_posts(self) -> None:
        table = struct.unpack_from("<I", self.data, 28)[0]
        count = struct.unpack_from("<H", self.data, 14)[0]
        names = {item["name"] for item in self.manifest["sprites"]}
        self.assertIn("TROOA1", names)
        for i in range(count):
            _hash, width, height, left, top, offset, size = struct.unpack_from(
                "<IHHhhII", self.data, table + i * 20
            )
            end = offset + size
            self.assertLessEqual(end, len(self.data))
            cursor = offset
            for _x in range(width):
                posts = self.data[cursor]
                cursor += 1
                for _post in range(posts):
                    post_top, length = self.data[cursor], self.data[cursor + 1]
                    cursor += 2
                    self.assertLessEqual(post_top + length, height)
                    cursor += (length + 7) // 8
            self.assertEqual(cursor, end)

    def test_picture_post_pad(self) -> None:
        import textures
        # width=1 height=4; one post at top 1, length 1, pad, pixel 0x2a, pad.
        data = struct.pack("<HHhhI", 1, 4, 0, 0, 12) + bytes(
            [1, 1, 0, 0x2A, 0, 0xFF]
        )
        picture = textures.parse_picture(data)
        self.assertEqual(picture.columns[0], ((1, b"\x2a"),))

    def test_texture_masks(self) -> None:
        masked = {t["name"]: t for t in self.manifest["textures"] if t.get("flags")}
        self.assertEqual(set(masked), {"BRNBIGC", "BRNBIGL", "BRNBIGR", "SKY1"})
        self.assertEqual(masked["BRNBIGC"]["mask_size"], 2048)
        self.assertIn("BAL1A0", {s["name"] for s in self.manifest["sprites"]})

    def test_specials(self) -> None:
        e1m1 = self.manifest["maps"][0]["specials"]
        self.assertEqual(e1m1["sector_tags"][1], 1)
        self.assertEqual(e1m1["sector_tags"][2], 1)
        self.assertEqual(e1m1["sector_specials"][7], 4)
        e1m2 = self.manifest["maps"][1]["specials"]
        self.assertEqual(e1m2["sector_specials"][8], 13)

    def test_report_budget(self) -> None:
        self.assertLessEqual(self.manifest["total_size"], self.manifest["budget"])
        self.assertEqual(self.manifest["total_size"], len(self.data))


if __name__ == "__main__":
    unittest.main()
