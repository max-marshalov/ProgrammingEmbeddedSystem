import contextlib
import io
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import Mock, patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import luch_zed


class ZedLauncherTest(unittest.TestCase):
    def setUp(self):
        scratch = tempfile.TemporaryDirectory()
        self.addCleanup(scratch.cleanup)
        self.source = Path(scratch.name) / "каталог с пробелами" / "main.luch"
        self.source.parent.mkdir()
        self.source.touch()
        self.symbols = Path(scratch.name) / "build/tcp/firmware.elf"

    def build_and_serve(self, emulator, build_error=None):
        def prepare_image(_elf, _bin, work, _objcopy):
            snapshot = work / "symbols.elf"
            snapshot.write_bytes(b"current session")
            return snapshot

        output = io.StringIO()
        with (
            patch.object(luch_zed, "SYMBOLS", self.symbols),
            patch.object(luch_zed, "compiler_command", return_value=["luch"]),
            patch.object(luch_zed.luch_debug, "tool", side_effect=str),
            patch.object(luch_zed.luch_debug, "prepare_image", side_effect=prepare_image),
            patch.object(luch_zed.luch_debug, "emulator", emulator),
            patch.object(luch_zed.subprocess, "run", side_effect=build_error) as build,
            contextlib.redirect_stdout(output),
        ):
            result = luch_zed.serve(self.source)
        self.assertEqual(build.call_args.kwargs["timeout"], luch_zed.BUILD_TIMEOUT_SECONDS)
        return result, build.call_args.args[0], output.getvalue()

    def test_publishes_symbols_for_the_ready_server(self):
        process = Mock()
        def wait_for_server_exit():
            self.assertEqual(self.symbols.read_bytes(), b"current session")
            return 0

        process.wait.side_effect = wait_for_server_exit

        @contextlib.contextmanager
        def emulator(_qemu, _work, port):
            self.assertEqual(port, 3335)
            self.assertFalse(self.symbols.exists())
            yield process, port

        result, command, output = self.build_and_serve(emulator)
        self.assertEqual(result, 0)
        self.assertEqual(command[1:5], [str(self.source), "--profile", "qemu", "-g"])
        self.assertIn("GDB server: 127.0.0.1:3335", output)
        self.assertEqual(list(self.symbols.parent.iterdir()), [self.symbols])

    def test_occupied_port_keeps_active_symbols(self):
        self.symbols.parent.mkdir(parents=True)
        self.symbols.write_bytes(b"active session")

        def emulator(*_args):
            raise RuntimeError("port already occupied")

        with self.assertRaisesRegex(RuntimeError, "port already occupied"):
            self.build_and_serve(emulator)
        self.assertEqual(self.symbols.read_bytes(), b"active session")
        self.assertEqual(list(self.symbols.parent.iterdir()), [self.symbols])

    def test_build_timeout_leaves_no_image_and_does_not_start_qemu(self):
        emulator = Mock()
        timeout = subprocess.TimeoutExpired("luch", luch_zed.BUILD_TIMEOUT_SECONDS)
        with self.assertRaisesRegex(RuntimeError, "Luch firmware build exceeded"):
            self.build_and_serve(emulator, timeout)
        emulator.assert_not_called()
        self.assertEqual(list(self.symbols.parent.iterdir()), [])
