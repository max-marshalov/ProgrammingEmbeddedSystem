import os
import re
from contextlib import nullcontext
import importlib.util
from pathlib import Path
import shutil
import signal
import socket
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch


COMPILER = Path(__file__).resolve().parents[2]
RUNNER = COMPILER / "tools/luch_debug.py"
FIXTURE = COMPILER / "src/test/resources/debugger"


def render_session(source):
    locations = {}
    for file in sorted(source.glob("*.luch")):
        for line, text in enumerate(file.read_text(encoding="utf-8").splitlines(), 1):
            marker = re.search(r"// ([A-Z_]+)$", text)
            if marker:
                name = marker[1]
                if name in locations:
                    raise ValueError(f"Duplicate debug marker: {name}")
                locations[name] = line
    template = (source / "session.gdb").read_text(encoding="utf-8")
    return re.sub(r"@([A-Z_]+)@", lambda marker: str(locations[marker[1]]), template), locations


class DebuggerFixtureTest(unittest.TestCase):
    def test_all_session_markers_resolve(self):
        session, _ = render_session(FIXTURE)
        self.assertNotRegex(session, r"@[A-Z_]+@")
        self.assertRegex(session, r"break calc\.luch:\d+")


@unittest.skipUnless(os.environ.get("LUCH_DEBUG_TEST_JAR"), "set LUCH_DEBUG_TEST_JAR to the built compiler JAR")
class DebuggerTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        scratch = tempfile.TemporaryDirectory(prefix="luch debug ")
        cls.addClassCleanup(scratch.cleanup)
        cls.work = Path(scratch.name)
        source = cls.work / "модули с пробелами"
        shutil.copytree(FIXTURE, source)
        session, cls.locations = render_session(source)
        cls.session = cls.work / "session.gdb"
        cls.session.write_text(session, encoding="utf-8")
        cls.elf = cls.work / "game.elf"
        cls.binary = cls.work / "game.bin"
        llvm = os.environ.get("LUCH_LLVM_BIN", "/usr/lib/llvm-23/bin")
        java = ["java", "-jar", Path(os.environ["LUCH_DEBUG_TEST_JAR"]).resolve()]
        subprocess.run(java + [source / "main.luch", "--profile", "qemu", "-g",
                               "--llvm-bin", llvm, "--runtime", COMPILER / "runtime", "-o", cls.binary],
                       check=True, timeout=60)
        cls.cmd = [sys.executable, RUNNER, cls.elf, "--llvm-bin", llvm]

    def invoke(self, *args):
        return subprocess.run(self.cmd + list(args), cwd=self.work, text=True,
                              capture_output=True, timeout=30)

    def test_imported_breakpoint_steps_shadowing_and_three_frames(self):
        result = self.invoke("--batch", self.session, "--timeout", "20")
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertIn("Luch GDB source-level checks passed.", result.stdout)

    def test_batch_filename_is_one_argument(self):
        script = self.work / "проверка; пробел.gdb"
        script.write_text("echo batch script completed\\n\n", encoding="utf-8")
        result = self.invoke("--batch", script)
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertIn("batch script completed", result.stdout)

    def test_batch_script_does_not_run_after_failed_connect(self):
        spec = importlib.util.spec_from_file_location("luch_debug", RUNNER)
        runner = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(runner)
        marker = self.work / "batch-ran"
        script = self.work / "mark.gdb"
        script.write_text(f"python open({ascii(str(marker))}, 'w').close()\n", encoding="ascii")
        # Reserve a loopback port without listening. Use real GDB and the
        # normal CLI path, substituting only the emulator's advertised port.
        with socket.socket() as reserved:
            reserved.bind(("127.0.0.1", 0))
            with patch.object(runner, "emulator", return_value=nullcontext((None, reserved.getsockname()[1]))):
                status = runner.main([*map(str, self.cmd[2:]), "--batch", str(script)])
        self.assertFalse(marker.exists(), "GDB executed the batch script despite a failed connection")
        self.assertNotEqual(0, status)

    def test_image_mismatch_even_when_reset_vectors_match(self):
        damaged = self.work / "different.bin"
        data = bytearray(self.binary.read_bytes())
        data[-1] ^= 1
        damaged.write_bytes(data)
        result = self.invoke("--bin", damaged, "--batch", self.session)
        self.assertNotEqual(0, result.returncode)
        self.assertIn("BIN bytes do not match", result.stderr)

    def test_occupied_ide_port(self):
        with socket.socket() as owner:
            owner.bind(("127.0.0.1", 0))
            owner.listen()
            port = str(owner.getsockname()[1])
            result = self.invoke("--serve", port)
        self.assertNotEqual(0, result.returncode)
        self.assertIn(f"port={port}", result.stderr)

    def test_missing_gdb(self):
        result = self.invoke("--gdb", str(self.work / "absent-gdb"))
        self.assertNotEqual(0, result.returncode)
        self.assertIn("Executable not found", result.stderr)

    def test_rtos_commands_on_an_image_without_the_kernel_module(self):
        commands = self.work / "absent-rtos.gdb"
        commands.write_text("rtos tasks\n", encoding="utf-8")
        result = self.invoke("--rtos", "--batch", commands)
        self.assertNotEqual(0, result.returncode)
        self.assertIn("no unique LUCH_RTOS descriptor", result.stderr)

    def test_mi2_reads_same_source_variable(self):
        requests = f"1-break-insert calc.luch:{self.locations['LEAF_STOP']}\n2-exec-continue\n3-data-evaluate-expression count\n4-gdb-exit\n"
        result = subprocess.run(self.cmd + ["--mi"], input=requests, text=True,
                                capture_output=True, timeout=30, cwd=self.work)
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertIn('reason="breakpoint-hit"', result.stdout)
        self.assertIn('3^done,value="3"', result.stdout)
        self.assertIn("4^exit", result.stdout)

    def test_external_ide_connection_and_port_cleanup(self):
        group = {"creationflags": subprocess.CREATE_NEW_PROCESS_GROUP} if os.name == "nt" else {}
        with subprocess.Popen(self.cmd + ["--serve", "0"], cwd=self.work, stdout=subprocess.PIPE,
                              text=True, **group) as server:
            try:
                address = server.stdout.readline().strip().removeprefix("GDB server: ")
                snapshot = server.stdout.readline().strip().removeprefix("ELF: ")
                self.assertRegex(address, r"^127\.0\.0\.1:[0-9]+$")
                gdb = os.environ.get("LUCH_GDB", "gdb-multiarch")
                result = subprocess.run([gdb, "-nx", "-batch", snapshot, "-ex", f"target remote {address}",
                                         "-x", self.session], text=True, capture_output=True,
                                        cwd=self.work, timeout=20)
                self.assertEqual(0, result.returncode, result.stdout + result.stderr)
                self.assertIn("Luch GDB source-level checks passed.", result.stdout)
            finally:
                if server.poll() is None:
                    server.send_signal(signal.CTRL_BREAK_EVENT if os.name == "nt" else signal.SIGTERM)
                    server.wait(timeout=10)
        host, port = address.split(":")
        with socket.socket() as check:
            self.assertNotEqual(0, check.connect_ex((host, int(port))))

    def test_relocated_sources_with_duplicate_basenames(self):
        source = self.work / "исходные модули"
        relocated = self.work / "перенесённые модули"
        source.mkdir()
        (source / "main.luch").write_text(
            "import left.shared as left;\nimport right.shared as right;\n"
            "fn main() {\n    let x: u32 = left.bump(10);\n    x = right.bump(x);\n}\n",
            encoding="utf-8")
        for name, increment in (("left", 2), ("right", 3)):
            module = source / name / "shared.luch"
            module.parent.mkdir()
            body = ("pub fn bump(x: u32) -> u32 {\r\n"
                    f"    /* 🐢 */ let y: u32 = x + {increment};\r\n"
                    "    return y;\r\n}\r\n")
            module.write_bytes(body.encode("utf-8-sig"))

        binary = self.work / "relocated.bin"
        llvm = os.environ.get("LUCH_LLVM_BIN", "/usr/lib/llvm-23/bin")
        jar = Path(os.environ["LUCH_DEBUG_TEST_JAR"]).resolve()
        subprocess.run(["java", "-jar", jar, source / "main.luch", "--profile", "qemu", "-g",
                        "--llvm-bin", llvm, "--runtime", COMPILER / "runtime", "-o", binary],
                       check=True, timeout=60)
        source.rename(relocated)
        commands = [f'set substitute-path "{source.as_posix()}" "{relocated.as_posix()}"',
                    "break left/shared.luch:3", "break right/shared.luch:3"]
        for module, expected in (("left", 12), ("right", 15)):
            fullname = (relocated / module / "shared.luch").as_posix()
            commands.extend(["continue", "python sal = gdb.selected_frame().find_sal()",
                             f"python assert sal.line == 3 and sal.symtab.fullname().replace(chr(92), '/') == {fullname!r}, sal",
                             f"python assert int(gdb.parse_and_eval('y')) == {expected}"])
        commands.append("disconnect")
        script = self.work / "relocated.gdb"
        script.write_text("\n".join(commands) + "\n", encoding="utf-8")
        result = subprocess.run([sys.executable, RUNNER, binary.with_suffix(".elf"), "--llvm-bin", llvm,
                                 "--batch", script, "--timeout", "20"], text=True,
                                capture_output=True, timeout=30)
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)


if __name__ == "__main__":
    unittest.main()
