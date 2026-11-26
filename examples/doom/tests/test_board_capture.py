from __future__ import annotations

import contextlib
import io
import struct
import sys
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "tools"))

import board_capture  # noqa: E402


class BoardCaptureTest(unittest.TestCase):
    def test_parse_capture_reconstructs_wrapped_cycles(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            out = Path(tmp)
            ccm = bytearray(board_capture.CCM_SIZE)
            struct.pack_into("<I", ccm, 0x8400, 2)
            struct.pack_into("<I", ccm, 0x8404, 0)
            struct.pack_into("<I", ccm, 0x8410, 30)
            struct.pack_into("<I", ccm, 0x842C, 1_680_000)
            struct.pack_into("<I", ccm, 0x8438, 400_000)
            struct.pack_into("<I", ccm, 0x8440, 2)
            struct.pack_into("<8I", ccm, 0x8460, 87, 42, 1, 2, 311, 2337, 638, 1)
            ccm[0x8000:0x8004] = b"\x81\x42\x24\x18"
            (out / "ccm.bin").write_bytes(ccm)
            (out / "dwt.bin").write_bytes(struct.pack("<I", 1234))

            result = board_capture.parse_capture(out, "autopilot")

            self.assertEqual(result["state"], 2)
            self.assertEqual(result["frames"], 30)
            self.assertEqual(result["elapsed_cycles"], (2 << 32) | 1234)
            self.assertEqual(result["cycle_wraps"], 2)
            self.assertEqual(result["flush_ms"], 10.0)
            self.assertEqual(result["i2c_speed_hz"], 400_000)
            self.assertEqual(result["completed"], 2)
            self.assertEqual(result["route_done"], 1)
            self.assertAlmostEqual(result["fps"], 30 * board_capture.CLOCK_HZ / result["elapsed_cycles"])
            self.assertEqual((out / "frame.bin").read_bytes()[:4], b"\x81\x42\x24\x18")
            self.assertTrue((out / "capture.json").is_file())

    def test_autopilot_tape_and_gdb_watchpoint(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            out = Path(tmp)
            board_capture.write_capture_inputs(out, auto=True, map_index=1)
            self.assertEqual(
                struct.unpack("<III", (out / "tape.bin").read_bytes()),
                (0, 0xA5, 1),
            )
            script = board_capture.gdb_commands(
                "autopilot", 10.0, "127.0.0.1", 3333
            )
            self.assertIn("target extended-remote 127.0.0.1:3333", script)
            self.assertIn("watch *(unsigned int *)0x10008400", script)
            self.assertIn("if *(unsigned int *)0x10008400 == 2", script)
            self.assertIn("dump binary memory ccm.bin 0x10000000 0x10008800", script)

    def test_manual_dry_run_clears_autopilot_magic(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            out = Path(tmp) / "capture"
            with contextlib.redirect_stdout(io.StringIO()):
                status = board_capture.main(
                    ["--mode", "manual", "--seconds", "1", "--dry-run", "--out", str(out)]
                )
            self.assertEqual(status, 0)
            self.assertEqual(
                struct.unpack("<III", (out / "tape.bin").read_bytes()),
                (0, 0, 0),
            )
            self.assertIn("shell sleep 1.000000", (out / "gdb-manual.gdb").read_text())


if __name__ == "__main__":
    unittest.main()
