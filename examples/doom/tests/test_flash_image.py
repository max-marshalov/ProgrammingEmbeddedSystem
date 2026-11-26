"""Validate the combined Doom flash image without board access."""

from __future__ import annotations

import hashlib
from pathlib import Path
import struct
import subprocess
import sys
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]
TOOLS = ROOT / "tools"
sys.path.insert(0, str(TOOLS))

import build_flash_image as flash  # noqa: E402

SCRIPT = TOOLS / "build_flash_image.py"
FIRMWARE_CAPACITY = 0x40000
ASSET_BASE = 0x08040000
FLASH_END = 0x08200000
ASSET_CAPACITY = FLASH_END - ASSET_BASE
ASSET_RUNTIME_LIMIT = 0x80000
VALID_ASSET_SIZE = 1200


def make_assets(**overrides) -> bytes:
    header = {
        "magic": b"DLCH",
        "version": 1,
        "header_size": 64,
        "maps": 1,
        "textures": 1,
        "flats": 1,
        "sprites": 1,
        "sky_offset": 168,
        "texture_table": 64,
        "flat_table": 80,
        "sprite_table": 92,
        "map_table": 112,
        "total": VALID_ASSET_SIZE,
    }
    unknown = set(overrides) - set(header)
    if unknown:
        raise ValueError(f"unknown fixture fields: {sorted(unknown)}")
    header.update(overrides)

    data = bytearray(VALID_ASSET_SIZE)
    struct.pack_into(
        "<4sHHHHHHIIIIII",
        data,
        0,
        header["magic"],
        header["version"],
        header["header_size"],
        header["maps"],
        header["textures"],
        header["flats"],
        header["sprites"],
        header["sky_offset"],
        header["texture_table"],
        header["flat_table"],
        header["sprite_table"],
        header["map_table"],
        header["total"],
    )
    payload_offset = 1192
    struct.pack_into("<IHHIHH", data, 64, 0, 8, 8, payload_offset, 1, 0)
    struct.pack_into("<IHHI", data, 80, 0, 8, 8, payload_offset)
    struct.pack_into("<IHHhhII", data, 92, 0, 8, 8, 0, 0, payload_offset, 4)
    struct.pack_into("<H9H9I", data, 112, 1, *([0] * 9), *([payload_offset] * 9))
    data[168:1192] = bytes(range(256)) * 4
    data[payload_offset:] = bytes(range(8))
    return bytes(data)


class FlashImageTest(unittest.TestCase):
    def setUp(self) -> None:
        temporary = tempfile.TemporaryDirectory(prefix="doom-flash-image-")
        self.addCleanup(temporary.cleanup)
        self.tmp = Path(temporary.name)
        self.firmware_path = self.tmp / "firmware.bin"
        self.assets_path = self.tmp / "assets.bin"
        self.out_path = self.tmp / "combined.bin"
        self.firmware = b"firmware\x00\xff"
        self.assets = make_assets()
        self.firmware_path.write_bytes(self.firmware)
        self.assets_path.write_bytes(self.assets)

    def assert_invalid_assets(self, assets: bytes, message: str) -> None:
        with self.assertRaisesRegex(ValueError, message):
            flash.validate_assets(assets)

    def test_valid_layout_and_padding(self) -> None:
        image = flash.build_flash_image(self.firmware, self.assets)
        expected = self.firmware + bytes(FIRMWARE_CAPACITY - len(self.firmware)) + self.assets
        self.assertEqual(image, expected)
        self.assertEqual(len(image), FIRMWARE_CAPACITY + len(self.assets))
        self.assertEqual(image[: len(self.firmware)], self.firmware)
        self.assertEqual(
            image[len(self.firmware) : FIRMWARE_CAPACITY],
            bytes(FIRMWARE_CAPACITY - len(self.firmware)),
        )
        self.assertEqual(image[FIRMWARE_CAPACITY:], self.assets)

    def test_firmware_capacity_boundary(self) -> None:
        firmware = bytes(range(256)) * (FIRMWARE_CAPACITY // 256)
        image = flash.build_flash_image(firmware, self.assets)
        self.assertEqual(image[:FIRMWARE_CAPACITY], firmware)
        self.assertEqual(image[FIRMWARE_CAPACITY:], self.assets)

    def test_write_outputs_and_sha256(self) -> None:
        out_path = self.tmp / "nested" / "combined image.bin"
        digest = flash.write_flash_image(self.firmware_path, self.assets_path, out_path)
        expected = flash.build_flash_image(self.firmware, self.assets)
        self.assertEqual(digest, hashlib.sha256(expected).hexdigest())
        self.assertEqual(out_path.read_bytes(), expected)
        self.assertEqual(
            Path(f"{out_path}.sha256").read_bytes(),
            f"{digest}  {out_path.name}\n".encode("utf-8"),
        )

    def test_sha256_sidecar_verifies_from_image_directory(self) -> None:
        out_path = self.tmp / "nested" / "combined.bin"
        flash.write_flash_image(self.firmware_path, self.assets_path, out_path)
        sidecar_path = Path(f"{out_path}.sha256")

        verified = subprocess.run(
            ["sha256sum", "-c", sidecar_path.name],
            cwd=out_path.parent,
            text=True,
            capture_output=True,
            check=False,
        )
        self.assertEqual(verified.returncode, 0, verified.stdout + verified.stderr)

        out_path.write_bytes(out_path.read_bytes() + b"corrupt")
        rejected = subprocess.run(
            ["sha256sum", "-c", sidecar_path.name],
            cwd=out_path.parent,
            text=True,
            capture_output=True,
            check=False,
        )
        self.assertNotEqual(rejected.returncode, 0)
        self.assertIn("FAILED", rejected.stdout + rejected.stderr)

    def test_cli_success(self) -> None:
        out_path = self.tmp / "cli" / "exact-name.bin"
        result = subprocess.run(
            [
                sys.executable,
                str(SCRIPT),
                "--firmware",
                str(self.firmware_path),
                "--assets",
                str(self.assets_path),
                "--out",
                str(out_path),
            ],
            text=True,
            capture_output=True,
            check=False,
        )
        self.assertEqual(result.returncode, 0, result.stderr)
        expected = flash.build_flash_image(self.firmware, self.assets)
        self.assertEqual(out_path.read_bytes(), expected)
        digest = hashlib.sha256(expected).hexdigest()
        self.assertEqual(
            Path(f"{out_path}.sha256").read_bytes(),
            f"{digest}  {out_path.name}\n".encode("utf-8"),
        )

    def test_oversized_firmware(self) -> None:
        firmware = bytes(FIRMWARE_CAPACITY + 1)
        with self.assertRaisesRegex(ValueError, "firmware.*maximum"):
            flash.build_flash_image(firmware, self.assets)

    def test_empty_firmware(self) -> None:
        with self.assertRaisesRegex(ValueError, "^firmware must not be empty$"):
            flash.build_flash_image(b"", self.assets)

    def test_bad_magic_version_and_header_size(self) -> None:
        cases = (
            ({"magic": b"NOPE"}, "magic"),
            ({"version": 2}, "version"),
            ({"header_size": 63}, "header size"),
        )
        for overrides, message in cases:
            with self.subTest(overrides=overrides):
                self.assert_invalid_assets(make_assets(**overrides), message)

    def test_counts_must_be_nonzero(self) -> None:
        for field in ("maps", "textures", "flats", "sprites"):
            with self.subTest(field=field):
                self.assert_invalid_assets(make_assets(**{field: 0}), field)

    def test_bad_total(self) -> None:
        self.assert_invalid_assets(make_assets(total=63), "smaller than")
        self.assert_invalid_assets(make_assets(total=ASSET_RUNTIME_LIMIT + 1), "runtime limit")
        self.assert_invalid_assets(self.assets[:-1], "truncated container")
        self.assert_invalid_assets(self.assets + b"\0", "trailing data")

    def test_truncated_header(self) -> None:
        for size in (0, 63):
            with self.subTest(size=size):
                self.assert_invalid_assets(self.assets[:size], "truncated container header")

    def test_table_out_of_range_and_overflow(self) -> None:
        tables = (
            ("texture_table", "texture table", 16),
            ("flat_table", "flat table", 12),
            ("sprite_table", "sprite table", 20),
            ("map_table", "map table", 56),
        )
        for field, label, entry_size in tables:
            with self.subTest(table=label, bounds="out-of-range"):
                assets = make_assets(**{field: VALID_ASSET_SIZE - entry_size + 1})
                self.assert_invalid_assets(assets, f"{label}.*exceeds asset total")
            with self.subTest(table=label, bounds="overflow"):
                assets = make_assets(**{field: 0xFFFFFFFF})
                self.assert_invalid_assets(assets, f"{label}.*overflows")

    def test_sky_out_of_range_and_overflow(self) -> None:
        assets = make_assets(sky_offset=VALID_ASSET_SIZE - 1024 + 1)
        self.assert_invalid_assets(assets, "sky.*exceeds asset total")
        assets = make_assets(sky_offset=0xFFFFFFF0)
        self.assert_invalid_assets(assets, "sky.*overflows")

    def test_asset_runtime_limit_boundary(self) -> None:
        self.assertLess(ASSET_RUNTIME_LIMIT, ASSET_CAPACITY)
        self.assertLessEqual(ASSET_BASE + ASSET_RUNTIME_LIMIT, FLASH_END)
        assets = make_assets(total=ASSET_RUNTIME_LIMIT).ljust(ASSET_RUNTIME_LIMIT, b"\0")
        self.assertEqual(flash.validate_assets(assets), None)
        image = flash.build_flash_image(self.firmware, assets)
        self.assertEqual(len(image), FIRMWARE_CAPACITY + ASSET_RUNTIME_LIMIT)
        self.assertEqual(image[FIRMWARE_CAPACITY:], assets)

        overflow = make_assets(total=ASSET_RUNTIME_LIMIT + 1).ljust(
            ASSET_RUNTIME_LIMIT + 1, b"\0"
        )
        self.assert_invalid_assets(overflow, "exceeds runtime limit")
        with self.assertRaisesRegex(ValueError, "exceeds runtime limit"):
            flash.build_flash_image(self.firmware, overflow)

    def test_missing_input_files(self) -> None:
        missing = self.tmp / "missing.bin"
        with self.assertRaises(FileNotFoundError):
            flash.write_flash_image(missing, self.assets_path, self.out_path)
        self.assertFalse(self.out_path.exists())
        with self.assertRaises(FileNotFoundError):
            flash.write_flash_image(self.firmware_path, missing, self.out_path)
        self.assertFalse(self.out_path.exists())

    def test_cli_failure_is_nonzero_and_useful(self) -> None:
        self.assets_path.write_bytes(make_assets(magic=b"NOPE"))
        result = subprocess.run(
            [
                sys.executable,
                str(SCRIPT),
                "--firmware",
                str(self.firmware_path),
                "--assets",
                str(self.assets_path),
                "--out",
                str(self.out_path),
            ],
            text=True,
            capture_output=True,
            check=False,
        )
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("ERROR:", result.stderr)
        self.assertIn("magic", result.stderr)
        self.assertFalse(self.out_path.exists())
        self.assertFalse(Path(f"{self.out_path}.sha256").exists())


if __name__ == "__main__":
    unittest.main()
