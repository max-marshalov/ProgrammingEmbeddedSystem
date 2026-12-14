import hashlib
import json
import os
from pathlib import Path
import shutil
import struct
import subprocess
import sys
import tempfile
import unittest


COMPILER = Path(__file__).resolve().parents[2]
TOOLS = COMPILER / "tools"


@unittest.skipUnless(os.environ.get("LUCH_DEBUG_TEST_JAR"), "set LUCH_DEBUG_TEST_JAR to the built JAR")
class RtosGdbTest(unittest.TestCase):
    def test_guest_ram_capture_and_commands(self):
        with tempfile.TemporaryDirectory(prefix="luch rtos ") as tmp:
            work = Path(tmp)
            shutil.copy(COMPILER / "src/test/resources/rtos-diagnostics/main.luch", work)
            shutil.copy(COMPILER / "runtime/rtos_debug.luch", work)
            extension = work / "debug commands"
            extension.mkdir()
            for name in ("luch_rtos_gdb.py", "luch_rtos_analysis.py"):
                shutil.copy(TOOLS / name, extension)
            llvm = os.environ.get("LUCH_LLVM_BIN", "/usr/lib/llvm-23/bin")
            jar = Path(os.environ["LUCH_DEBUG_TEST_JAR"]).resolve()
            subprocess.run(["java", "-jar", jar, work / "main.luch", "--profile", "qemu", "-g",
                            "--llvm-bin", llvm, "--runtime", COMPILER / "runtime", "-o", work / "diag.bin"],
                           check=True, timeout=60)
            wrong_image = bytearray((work / "diag.elf").read_bytes())
            offsets, = struct.unpack_from("<I", wrong_image, 28)
            stride, count = struct.unpack_from("<HH", wrong_image, 42)
            for index in range(count):
                kind, offset, _, _, size, _, flags, _ = struct.unpack_from("<8I", wrong_image, offsets + index * stride)
                if kind == 1 and size and flags == 4:
                    wrong_image[offset] ^= 1
                    break
            else:
                self.fail("no immutable vector segment in QEMU fixture")
            (work / "wrong.elf").write_bytes(wrong_image)
            script = work / "session.gdb"
            load = "source " + (extension / "luch_rtos_gdb.py").as_posix() + "\n"
            script.write_text(load + load + """\
set pagination off
break fixture_ready
break fixture_done
break fixture_gap
break fixture_resynced
break fixture_frozen
continue
python
import json
def query(cmd):
    return json.loads(gdb.execute("rtos " + cmd, to_string=True))
def rejected(cmd, expected):
    try:
        gdb.execute("rtos " + cmd, to_string=True)
    except gdb.error as error:
        assert expected in str(error), error
    else:
        raise AssertionError(cmd + " unexpectedly succeeded")
assert [t["id"] for t in query("tasks")] == [1, 2, 3]
assert query("trace")["enabled"] == 0
end
rtos trace start
python assert query("trace")["enabled"] == 2
continue
python
assert {entry["kind"] for entry in query("diagnose")} >= {"deadline_miss", "priority_inversion", "deadlock"}
assert len(query("resources")) == 2
assert query("context 1")["registers"]["pc"] == 0x20000084
assert query("context 2")["registers"]["xpsr"] & 511 == 0
assert query("stats")["isr_ticks"] == {"15": 2, "40": 1}
assert query("state 0")["history_known"]
assert query("timeline")
rejected("context 404", "unknown task")
end
rtos trace dump "snapshot data.json"
rtos crash crash.json
rtos trace stop
tbreak hook if tick == 18
continue
python assert query("trace dump")["snapshot"]["tick"] == 17 and query("trace")["enabled"] == 0
rtos trace start
tbreak hook if tick == 20
continue
python
fresh = query("trace dump")
assert fresh["baseline"]["tick"] == 18
assert [event["kind"] for event in fresh["events"]] == ["SNAPSHOT", "PRIORITY_CHANGE", "PRIORITY_CHANGE"]
end
continue
python
assert query("trace")["lost"] > 0
assert not query("stats")["history_known"]
assert len(query("tasks")) == 3
end
rtos trace stop
python assert query("trace")["enabled"] == 0
rtos trace start
python assert query("trace")["enabled"] == 2
continue
python assert query("stats")["critical_ticks"] == 3
continue
python
assert query("trace")["frozen"] == 1
rejected("trace start", "frozen")
busy_arg = gdb.lookup_static_symbols("LUCH_RTOS")[0].value()["busy"]
gdb.selected_inferior().write_memory(int(busy_arg.address), b"\\x01\\0\\0\\0")
rejected("tasks", "update in progress")
end
rtos crash interrupted.json
symbol-file wrong.elf
python rejected("tasks", "immutable target bytes differ")
symbol-file
python rejected("tasks", "no unique LUCH_RTOS descriptor")
disconnect
""", encoding="utf-8")
            result = subprocess.run([sys.executable, TOOLS / "luch_debug.py", work / "diag.elf",
                                     "--llvm-bin", llvm, "--batch", script, "--timeout", "45"],
                                    cwd=work, capture_output=True, text=True, timeout=60)
            self.assertEqual(0, result.returncode, result.stdout + result.stderr)
            snapshot = json.loads((work / "snapshot data.json").read_text(encoding="utf-8"))
            self.assertEqual(hashlib.sha256((work / "diag.elf").read_bytes()).hexdigest(), snapshot["elf_sha256"])
            self.assertEqual(0x4c554348, snapshot["build_id"])
            self.assertEqual(2, snapshot["snapshot"]["current"])
            crash = json.loads((work / "crash.json").read_text(encoding="utf-8"))
            self.assertIn("pc", crash["halt"]["registers"])
            self.assertEqual(0, crash["halt"]["fault_status"]["cfsr"])
            self.assertNotIn("bfar", crash["halt"]["fault_status"])
            self.assertTrue(all(0 < len(s["bytes"]) <= 512 for s in crash["halt"]["stacks"]))
            self.assertTrue(any(s["owner"] == "cpu" for s in crash["halt"]["stacks"]))
            interrupted = json.loads((work / "interrupted.json").read_text(encoding="utf-8"))
            self.assertIsNone(interrupted["snapshot"])
            self.assertIn("update in progress", interrupted["reason"])
            self.assertIn("pc", interrupted["halt"]["registers"])


if __name__ == "__main__":
    unittest.main()
