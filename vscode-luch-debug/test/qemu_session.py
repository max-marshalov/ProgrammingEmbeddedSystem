"""End-to-end DAP client. Runs a fresh Kotlin adapter, GDB and QEMU for each test."""
import base64
import json
import os
from pathlib import Path
import queue
import subprocess
import sys
import threading
import time
import statistics
import socket
import tempfile
import unittest

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
SOURCE = HERE / "firmware/main.luch"
TARGET = HERE.parent / "adapter/target"
JAR = Path(os.environ.get("LUCH_ADAPTER_JAR", TARGET / "luch-debug-adapter.jar"))
ELF = TARGET / "live-fixture.elf"
LLVM = os.environ.get("LUCH_LLVM_BIN", "/usr/lib/llvm-23/bin")


class Client:
    def __init__(self):
        self.proc = subprocess.Popen(["java", "-jar", str(JAR)], stdin=subprocess.PIPE, stdout=subprocess.PIPE)
        self.inbox = queue.Queue()
        self.pending = []
        self.seq = 0
        threading.Thread(target=self.read, daemon=True).start()

    def read(self):
        stream = self.proc.stdout
        while header := stream.readline():
            size = int(header.split(b":")[1])
            assert stream.readline() == b"\r\n"
            self.inbox.put(json.loads(stream.read(size)))
        self.inbox.put({"event": "EOF"})

    def wait(self, pred):
        deadline = time.monotonic() + 18
        for i, msg in enumerate(self.pending):
            if pred(msg):
                return self.pending.pop(i)
        while True:
            try:
                msg = self.inbox.get(timeout=max(0.01, deadline - time.monotonic()))
            except queue.Empty:
                raise AssertionError("Timed out: " + str(self.pending[-12:]))
            if pred(msg):
                return msg
            if msg.get("event") == "EOF":
                raise AssertionError("Unexpected EOF: " + str(self.pending[-12:]))
            self.pending.append(msg)

    def call(self, cmd, args=None, ok=True, error_contains=None):
        self.seq += 1
        wire = json.dumps(dict(seq=self.seq, type="request", command=cmd, arguments=args or {})).encode()
        self.proc.stdin.write(f"Content-Length: {len(wire)}\r\n\r\n".encode() + wire)
        self.proc.stdin.flush()
        reply = self.wait(lambda m: m.get("request_seq") == self.seq)
        assert reply["success"] == ok, (reply, self.pending[-12:])
        if error_contains is not None:
            assert error_contains in reply["message"], reply
        return reply.get("body", {})

    def event(self, name, match=lambda b: True):
        return self.wait(lambda m: m.get("event") == name and match(m.get("body", {})))["body"]

    def close(self):
        self.proc.stdin.close()
        try:
            self.proc.wait(timeout=12)
        except subprocess.TimeoutExpired:
            self.proc.terminate()  # Give the JVM shutdown hook a chance to reap its server.
            try:
                self.proc.wait(timeout=4)
            except subprocess.TimeoutExpired:
                if sys.platform.startswith("linux"):
                    from endurance import children
                    for child in children(self.proc.pid):
                        try: os.kill(int(child), 9)
                        except ProcessLookupError: pass
                self.proc.kill()
                self.proc.wait(timeout=4)
            raise
        finally:
            self.proc.stdout.close()


class Qemu(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        compiler = ROOT / "compiler"
        subprocess.run(["java", "-jar", str(compiler / "target/compiler-0.1.0-SNAPSHOT.jar"), str(SOURCE),
                        "--profile", "qemu", "-g", "--runtime", str(compiler / "runtime"),
                        "--llvm-bin", LLVM, "-o", str(ELF.with_suffix(".bin"))], check=True, timeout=60)

    def setUp(self):
        self.c = Client()
        self.addCleanup(self.c.close)
        self.c.call("initialize", {"adapterID": "luch", "linesStartAt1": True})
        self.config = dict(program=str(ELF), cwd=str(ROOT), server=dict(kind="qemu", mode="managed", llvmBin=LLVM),
                           stopOnEntry=True, live={"intervalMs": 100})

    def test_debug_and_live(self):
        c = self.c
        c.call("launch", self.config)
        c.event("initialized")
        bp = {"source": {"path": str(SOURCE)}, "breakpoints": [{"line": 7}]}
        self.assertTrue(c.call("setBreakpoints", bp)["breakpoints"][0]["verified"])
        c.call("configurationDone")
        c.event("stopped")
        c.call("continue")
        stop = c.event("stopped")
        self.assertEqual("breakpoint", stop["reason"])
        frame = c.call("stackTrace", {"threadId": stop["threadId"]})["stackFrames"][0]
        self.assertEqual(7, frame["line"])
        scopes = c.call("scopes", {"frameId": frame["id"]})["scopes"]
        variables = c.call("variables", {"variablesReference": scopes[0]["variablesReference"]})["variables"]
        self.assertIn("local", [v["name"] for v in variables])
        self.assertEqual("1", c.call("evaluate", {"expression": "local", "frameId": frame["id"]})["result"])
        insns = c.call("disassemble", {"memoryReference":frame["instructionPointerReference"], "instructionCount":3})["instructions"]
        self.assertTrue(all(i.get("instructionBytes") for i in insns))
        regs = {reg["name"]:reg["value"] for reg in c.call("luch.registers.list")["registers"]}
        state = c.call("luch.getTargetState")
        auth = dict(confirmed=True, generation=state["generation"], stopEpoch=state["stopEpoch"])
        expected = int(regs["r4"], 0) ^ 1
        try:
            c.call("luch.registers.write", dict(auth, name="r4", value=hex(expected)))
            actual = {r["name"]:r["value"] for r in c.call("luch.registers.list")["registers"]}
            self.assertEqual(expected, int(actual["r4"], 0))
        finally:
            c.call("luch.registers.write", dict(auth, name="r4", value=regs["r4"]))
        c.call("luch.registers.write", dict(auth, name="pc", value="0x1"), ok=False)
        addr = c.call("luch.memory.resolve", {"symbol":"sample.values[1]"})["address"]
        value = c.call("readMemory", {"memoryReference":addr, "count":4})["data"]
        self.assertEqual(bytes([29,0,0,0]), base64.b64decode(value))
        c.call("luch.memory.write", dict(auth, address=addr, hex="2a000000", stopEpoch=state["stopEpoch"]-1), ok=False)
        self.assertEqual(4, c.call("luch.memory.write", dict(auth, address=addr, hex="2a000000"))["bytesWritten"])
        value = c.call("readMemory", {"memoryReference":addr, "count":4})["data"]
        self.assertEqual(bytes([42,0,0,0]), base64.b64decode(value))
        c.call("luch.memory.write", dict(auth, address=addr, hex="1d000000"))
        c.call("setBreakpoints", dict(bp, breakpoints=[]))
        c.call("stepOut")
        caller = c.call("stackTrace", {"threadId":c.event("stopped")["threadId"]})["stackFrames"][0]
        self.assertEqual("main", caller["name"])
        self.assertIn(caller["line"], (12,13))
        c.call("variables", {"variablesReference": scopes[0]["variablesReference"]}, ok=False)
        c.call("luch.live.setExpressions", {"revision": 1, "expressions": [
            "counter", "sample.values[1]", "sample.fraction", "sample.signed", "counter*2", "local", "increment()", "sample",
            "4294967295u32 + 1u32", "sample.fraction * 2.0", "sample.signed + counter"]})
        c.call("luch.live.subscribe", {"consumerId": "view"})
        halted = c.event("luch.live.samples", lambda b: b["state"] == "HALTED")
        print("HALTED", halted, flush=True)
        rows = {r["expression"]: r for r in halted["rows"]}
        self.assertEqual("29", rows["sample.values[1]"]["value"])
        self.assertEqual("-7", rows["sample.signed"]["value"])
        self.assertEqual("1.5", rows["sample.fraction"]["value"])
        self.assertEqual("unavailable", rows["local"]["quality"])
        self.assertEqual("unavailable", rows["increment()"]["quality"])
        self.assertIn(".values", rows["sample"]["children"])
        self.assertEqual(("0","u32"), (rows["4294967295u32 + 1u32"]["value"], rows["4294967295u32 + 1u32"]["type"]))
        self.assertEqual(("3.0","float"), (rows["sample.fraction * 2.0"]["value"], rows["sample.fraction * 2.0"]["type"]))
        self.assertEqual("unavailable", rows["sample.signed + counter"]["quality"])
        c.call("continue")
        running = []
        for _ in range(3):
            batch = c.event("luch.live.samples", lambda b: b["state"] == "RUNNING")
            cells = {r["expression"]: r for r in batch["rows"]}
            n = int(cells["counter"]["value"])
            self.assertEqual(2*n & 0xffffffff, int(cells["counter*2"]["value"]))
            self.assertNotIn("address", cells["counter*2"])
            running.append(n)
        print("RUNNING counter", running, flush=True)
        self.assertGreater(len(set(running)), 1)
        read = c.call("luch.memory.readRunning", {"address":addr, "generation":state["generation"], "count":4})
        self.assertEqual(bytes([29,0,0,0]),base64.b64decode(read["data"]))
        c.call("luch.memory.readRunning", {"address":"0x40000000", "generation":state["generation"], "count":4},ok=False)
        c.call("luch.live.setExpressions", {"revision":2,"expressions":["counter","sample.values[2]"]})
        self.assertEqual(2,c.call("luch.live.setExpressions", {"revision":1,"expressions":[]})["revision"])
        latest=c.event("luch.live.samples",lambda b:b["state"]=="RUNNING" and b["revision"]==2)
        self.assertEqual("unavailable",latest["rows"][1]["quality"])
        c.call("pause")
        c.event("stopped")
        c.call("luch.live.unsubscribe", {"subscriptionId": "view"})
        c.call("readMemory", {"memoryReference": "0x40000000", "count": 4}, ok=False)
        data = c.call("readMemory", {"memoryReference": "0x2001fffe", "count": 4})
        self.assertEqual(2, data["unreadableBytes"])
        c.call("disconnect")

    def test_source_and_instruction_steps(self):
        c = self.c
        c.call("launch", self.config)
        c.call("setBreakpoints", {"source":{"path":str(SOURCE)}, "breakpoints":[{"line":12}]})
        c.call("configurationDone")
        c.event("stopped")
        c.call("continue")
        stop = c.event("stopped")
        c.call("setBreakpoints", {"source":{"path":str(SOURCE)}, "breakpoints":[]})
        def step(command, granularity="statement"):
            c.call(command, {"threadId":stop["threadId"], "granularity":granularity})
            event = c.event("stopped")
            return c.call("stackTrace",{"threadId":event["threadId"]})["stackFrames"][0]
        self.assertEqual("increment",step("stepIn")["name"])
        self.assertEqual(7,step("next")["line"])
        start = step("stepOut")
        self.assertEqual("main",start["name"])
        self.assertNotEqual(start["instructionPointerReference"],step("next","instruction")["instructionPointerReference"])
        c.call("disconnect")

    @unittest.skipUnless(sys.platform.startswith("linux"), "uses Linux procfs to identify the owned QEMU")
    def test_lost_target_terminates_without_a_client_command(self):
        from endurance import children
        c = self.c
        c.call("launch",self.config)
        c.call("configurationDone")
        c.event("stopped")
        c.call("continue")
        c.event("continued")
        descendants = children(c.proc.pid)
        qemu = [int(p) for p in descendants if Path("/proc",p,"exe").resolve().name == "qemu-system-arm"]
        self.assertEqual(1,len(qemu))
        # SIGTERM lets QEMU send a normal inferior exit. SIGKILL drops both
        # sockets before the test-owned emulator can complete the protocol.
        os.kill(qemu[0],9)
        c.event("luch.target.state",lambda s:s["state"]=="UNKNOWN")
        c.event("terminated")
        c.proc.wait(timeout=6)
        self.assertFalse(any(Path("/proc",p).exists() for p in descendants))

    def test_reject_flash_on_attach(self):
        self.config.update(haltOnAttach=True, flashOnLaunch=True, server={
            "kind": "openocd", "mode": "external", "gdbAddress": "127.0.0.1:3333"})
        self.c.call("attach", self.config, ok=False, error_contains="flash/reset/entry are forbidden")

    def test_control_latency_and_round_robin_under_budget(self):
        c=self.c
        self.config["live"].update(maxReadRequestsPerCycle=1,maxBytesPerCycle=4)
        c.call("launch",self.config)
        c.call("configurationDone")
        c.event("stopped")
        expressions=["counter","sample.values[1]","sample.signed","sample.fraction"]
        c.call("luch.live.setExpressions",{"revision":1,"expressions":expressions})
        for enabled in (False,True):
            if enabled:
                c.call("luch.live.subscribe",{"consumerId":"view"})
                c.call("luch.live.subscribe",{"consumerId":"plot"})
            times=[]
            seen=set()
            for i in range(20):
                c.call("continue")
                c.event("continued")
                if enabled:
                    batch=c.event("luch.live.samples",lambda b:b["state"]=="RUNNING")
                    self.assertLessEqual(batch["reads"],1)
                    self.assertLessEqual(batch["bytes"],4)
                    seen.update(r["expression"] for r in batch["rows"] if r["quality"]=="RUNNING")
                start=time.monotonic()
                c.call("pause")
                c.event("stopped")
                times.append(1000*(time.monotonic()-start))
            p95=statistics.quantiles(times,n=20,method="inclusive")[-1]
            print(f"Pause p95, sampling={enabled}: {p95:.1f} ms",flush=True)
            self.assertLess(p95,300)
            if enabled: self.assertEqual(set(expressions),seen)
        c.call("disconnect")

    def test_live_connection_loss_keeps_primary_debug_session(self):
        # Substitute the optional monitor only. The CLI starts genuine QEMU/GDB.
        with tempfile.TemporaryDirectory() as folder:
            rendezvous=Path(folder)/"port"
            wrapper=Path(folder)/"launcher"
            wrapper.write_text("#!/usr/bin/env python3\nimport os,sys,pathlib\n"
                "args=sys.argv[1:]\ni=args.index('--inspect-port')\n"
                f"pathlib.Path({str(rendezvous)!r}).write_text(args[i+1])\n"
                "del args[i:i+2]\nos.execv(sys.executable,[sys.executable,*args])\n")
            wrapper.chmod(0o755)
            commands=[]
            def peer():
                until=time.monotonic()+10
                while not rendezvous.exists() and time.monotonic()<until: time.sleep(.01)
                with socket.create_connection(("127.0.0.1",int(rendezvous.read_text())),3) as sock:
                    sock.settimeout(8)
                    with sock.makefile("rb") as stream:
                        sock.sendall(b'{"QMP":{}}\n')
                        commands.append(json.loads(stream.readline())["execute"])
                        sock.sendall(b'{"return":{}}\n')
                        commands.append(json.loads(stream.readline())["execute"])
            worker=threading.Thread(target=peer,daemon=True)
            worker.start()
            c=self.c
            self.config["server"]["python"]=str(wrapper)
            c.call("launch",self.config)
            c.call("configurationDone")
            c.event("stopped")
            c.call("continue")
            c.event("continued")
            c.call("luch.live.setExpressions",{"revision":1,"expressions":["counter"]})
            c.call("luch.live.subscribe",{"consumerId":"view"})
            row=c.event("luch.live.samples",lambda b:b["state"]=="RUNNING")["rows"][0]
            self.assertEqual("unavailable",row["quality"])
            self.assertFalse(c.call("luch.getCapabilities")["runningRead"])
            self.assertEqual("RUNNING",c.call("luch.getTargetState")["state"])
            c.call("pause")
            c.event("stopped")
            self.assertTrue(c.call("threads")["threads"])
            c.call("disconnect")
            worker.join(timeout=3)
            self.assertEqual(["qmp_capabilities","human-monitor-command"],commands)


if __name__ == "__main__":
    unittest.main(verbosity=2)
