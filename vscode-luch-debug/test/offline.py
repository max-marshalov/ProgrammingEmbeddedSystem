"""Protocol failures and STM32 policy using only fixtures and loopback sockets."""
import json
import os
from pathlib import Path
import socket
import subprocess
import tempfile
import threading
import time
import unittest
from qemu_session import Client, JAR, ELF, LLVM, ROOT

SVD = """<device><name>STM32F407</name><size>32</size><peripherals>
<peripheral><name>GPIOA</name><baseAddress>0x40020000</baseAddress><registers>
<register><name>ODR</name><addressOffset>0x14</addressOffset><fields>
<field><name>DATA</name><bitRange>[3:0]</bitRange><enumeratedValues><enumeratedValue>
<name>On</name><value>1</value></enumeratedValue></enumeratedValues></field></fields></register>
<cluster><name>BANK%s</name><dim>2</dim><dimIncrement>0x10</dimIncrement><addressOffset>0x80</addressOffset>
<register><name>STATUS</name><addressOffset>4</addressOffset><readAction>clear</readAction></register></cluster>
</registers></peripheral>
<peripheral derivedFrom="GPIOA"><name>GPIOD</name><baseAddress>0X40020C00</baseAddress></peripheral>
</peripherals></device>"""


class Tcl(unittest.TestCase):
    def probe(self, frames, count=1, delay=0, addr="0x20000020"):
        commands = []
        with socket.socket() as server:
            server.settimeout(4)
            server.bind(("127.0.0.1", 0))
            server.listen()
            def reply():
                with server.accept()[0] as peer:
                    while True:
                        request = bytearray()
                        while (b := peer.recv(1)) and b != b"\x1a":
                            request.extend(b)
                        if not b:
                            break
                        commands.append(request.decode())
                        time.sleep(delay)
                        try:
                            for part in frames:
                                peer.sendall(part)
                                time.sleep(0.01)
                        except OSError:
                            return
                        if not frames or delay:
                            return
            worker = threading.Thread(target=reply, daemon=True)
            worker.start()
            run = subprocess.run(["java", "-jar", str(JAR), "--qualify-tcl", str(server.getsockname()[1]),
                "stm32f4x.cpu", addr, str(count), "100"], text=True, capture_output=True, timeout=6)
            worker.join(timeout=3)
        return run, commands

    def test_fragmented_word_and_command_allowlist(self):
        run, commands = self.probe([b"0x", b"dead", b"beef", b"\x1a"], count=2)
        self.assertEqual(0, run.returncode, run.stderr)
        self.assertEqual(["stm32f4x.cpu read_memory 0x20000020 32 1"]*2, commands)
        self.assertEqual([0xdeadbeef]*2, [json.loads(line)["value"] for line in run.stdout.splitlines()])

    def test_eof_delay_and_invalid_payload(self):
        for frames, delay in [([],0), ([b"0xff\x1a"],0.8), ([b"0x20 0x21\x1a"],0)]:
            with self.subTest(frames=frames, delay=delay):
                run, commands=self.probe(frames,count=2,delay=delay)
                self.assertNotEqual(0,run.returncode)
                self.assertEqual(1,len(commands))

    def test_forbidden_address_before_connect(self):
        with socket.socket() as server:
            server.bind(("127.0.0.1", 0))
            server.listen()
            run=subprocess.run(["java","-jar",str(JAR),"--qualify-tcl",str(server.getsockname()[1]),
                "stm32f4x.cpu","0x40000000","1","100"],text=True,capture_output=True,timeout=4)
            server.setblocking(False)
            with self.assertRaises(BlockingIOError):
                server.accept()
        self.assertNotEqual(0,run.returncode)


class OpenOcdPolicy(unittest.TestCase):
    def setUp(self):
        temp=tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.work=Path(temp.name)
        self.transcript=self.work/"commands.log"
        fake=self.work/"fixture-gdb"
        fake.write_text((Path(__file__).parent/"fake_mi.py").read_text(),encoding="utf-8")
        fake.chmod(0o755)
        self.svd=self.work/"fixture.svd"
        self.svd.write_text(SVD)
        self.config=dict(program=str(ELF),cwd=str(self.work),gdbPath=str(fake),
            server=dict(kind="openocd",mode="external",gdbAddress="127.0.0.1:23339",llvmBin=LLVM),
            device="STM32F407VG",svdPath=str(self.svd),stopOnEntry=True)
        self.c=Client()
        self.addCleanup(self.c.close)
        self.c.call("initialize",{"adapterID":"luch"})

    def test_rtos_tcl_cannot_share_gdb_port(self):
        self.config["server"].update(rtosTarget="stm32f4x.cpu", rtosTclPort=23339)
        self.c.call("launch", self.config, ok=False, error_contains="RTOS Tcl and GDB ports must differ")
        self.assertFalse(self.transcript.exists())

    def test_attach_without_async_stop_checks_thread_state(self):
        (self.work / "connect-thread-state").write_text("stopped")
        self.c.call("attach", dict(self.config, haltOnAttach=True))
        self.c.call("configurationDone")
        stop = self.c.event("stopped")
        self.assertEqual(7, stop["threadId"])
        self.assertTrue(stop["allThreadsStopped"])
        self.assertEqual("HALTED", self.c.call("luch.getTargetState")["state"])
        self.c.call("disconnect")

    def test_connect_alone_does_not_authorize_flash(self):
        (self.work / "connect-thread-state").write_text("running")
        self.c.call("launch", dict(self.config, flashOnLaunch=True), ok=False,
                    error_contains="Server did not confirm a halt")
        commands = self.transcript.read_text()
        self.assertIn("-thread-info", commands)
        self.assertNotIn("-target-download", commands)

    def test_flash_before_breakpoints_and_reset_generation(self):
        c=self.c
        c.call("launch",dict(self.config,flashOnLaunch=True,verifyFlash=True,resetMode="system"))
        bp=c.call("setFunctionBreakpoints",{"breakpoints":[{"name":"main"}]})
        self.assertTrue(bp["breakpoints"][0]["verified"])
        cmds = self.transcript.read_text().splitlines()
        resets = [i for i, cmd in enumerate(cmds) if "monitor reset halt" in cmd]
        self.assertEqual(2, len(resets))
        download = cmds.index("-target-download")
        verify = next(i for i, cmd in enumerate(cmds) if "compare-sections" in cmd)
        breakpoint = next(i for i, cmd in enumerate(cmds) if "-break-insert" in cmd)
        self.assertLess(resets[0], download)
        self.assertLess(download, verify)
        self.assertLess(verify, resets[1])
        self.assertLess(resets[1], breakpoint)
        c.call("configurationDone")
        c.event("stopped")
        before=c.call("luch.getTargetState")
        before_reset=len(self.transcript.read_text().splitlines())
        c.call("luch.target.reset",{"after":"halt"})
        after=c.call("luch.getTargetState")
        self.assertGreater(after["generation"],before["generation"])
        cmds=self.transcript.read_text()
        self.assertIn('-interpreter-exec console "monitor reset halt"',cmds.splitlines()[before_reset:])
        self.assertNotIn("-exec-continue",cmds)
        c.call("disconnect")

    def managed(self, port):
        plugin = self.work / "plugins"
        exe = plugin / "com.st.stm32cube.ide.mcu.externaltools.openocd.win32_fixture/tools/bin/openocd"
        exe.parent.mkdir(parents=True, exist_ok=True)
        exe.write_bytes((Path(__file__).parent / "fake_openocd.py").read_bytes().replace(b"\r\n", b"\n"))
        exe.chmod(0o755)
        scripts = plugin / "com.st.stm32cube.ide.mcu.debug.openocd_fixture/resources/openocd/st_scripts"
        scripts.mkdir(parents=True, exist_ok=True)
        self.scripts = str(scripts)
        return dict(self.config, server=dict(kind="openocd", mode="managed", executable=str(exe),
                    gdbPort=port, configFiles=["board.cfg"], llvmBin=LLVM))

    def test_owned_server_released_on_stop_eof_and_failed_launch(self):
        # Reserve the ephemeral number throughout the test. On Linux a
        # non-listening reusable socket can share the bind with the fixture.
        reservation = self.reserve_port()
        port = reservation.getsockname()[1]
        cfg = self.managed(port)
        for action in ("disconnect", "terminate", "eof", "verify-failure"):
            with self.subTest(action=action):
                client = Client()
                try:
                    client.call("initialize", {})
                    record = self.work / "openocd.json"
                    record.unlink(missing_ok=True)
                    if action == "verify-failure":
                        (self.work / "mismatch").touch()
                        client.call("launch", dict(cfg, flashOnLaunch=True, verifyFlash=True),
                                    ok=False, error_contains="MIS-MATCHED")
                    else:
                        client.call("launch", cfg)
                    child = json.loads(record.read_text())
                    self.assertEqual(["-s", self.scripts, "-c", "set LUCH_STLINK_DAP 1", "-f", "board.cfg"], child["args"][:6])
                    if action != "verify-failure":
                        client.call("configurationDone")
                        if action == "eof":
                            client.proc.stdin.close()
                        else:
                            client.call(action)
                    if action == "eof":
                        client.proc.wait(timeout=8)
                    with self.assertRaises(ProcessLookupError):
                        os.kill(child["pid"], 0)
                    with socket.socket() as probe:
                        probe.setsockopt(socket.SOL_SOCKET,socket.SO_REUSEADDR,1)
                        probe.bind(("127.0.0.1", port))
                        probe.listen()
                finally:
                    client.close()

    def reserve_port(self):
        reservation = socket.socket()
        self.addCleanup(reservation.close)
        reservation.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        reservation.bind(("127.0.0.1", 0))
        return reservation

    def test_busy_port_rejects_managed_and_survives_external_attach(self):
        with socket.socket() as existing:
            existing.bind(("127.0.0.1", 0))
            existing.listen()
            port = existing.getsockname()[1]
            self.c.call("launch", self.managed(port), ok=False)
            self.c.proc.wait(timeout=8)
            self.assertFalse((self.work / "openocd.json").exists())
            client = Client()
            try:
                client.call("initialize", {})
                client.call("attach", dict(self.config, haltOnAttach=True, server=dict(
                    kind="openocd", mode="external", gdbAddress=f"127.0.0.1:{port}")))
                client.call("disconnect")
                client.proc.wait(timeout=8)
            finally:
                client.close()
            with socket.create_connection(existing.getsockname(), timeout=1):
                existing.accept()[0].close()

    def test_openocd_timeout_after_tcl_before_gdb(self):
        (self.work / "tcl-only").touch()
        with socket.socket() as sock:
            sock.bind(("127.0.0.1", 0))
            cfg = self.managed(sock.getsockname()[1])
        cfg["server"]["startupTimeoutMs"] = 1500
        cfg["live"] = {"transport": "openocd-tcl"}
        self.c.call("launch", cfg, ok=False, error_contains="OpenOCD opened its Tcl port")
        self.assertFalse(self.transcript.exists())

    def test_openocd_start_failure_preserves_probe_error(self):
        (self.work / "probe-error").touch()
        with socket.socket() as sock:
            sock.bind(("127.0.0.1", 0))
            cfg = self.managed(sock.getsockname()[1])
        self.c.call("launch", cfg, ok=False, error_contains="Error: open failed (unable to open device)")
        self.assertFalse(self.transcript.exists())

    def test_running_sram_tcl_samples(self):
        with socket.socket() as s:
            s.bind(("127.0.0.1",0))
            cfg=self.managed(s.getsockname()[1])
        cfg["live"]={"transport":"openocd-tcl"}
        self.c.call("launch",cfg)
        self.c.call("configurationDone")
        self.assertTrue(self.c.call("luch.getCapabilities")["runningRead"])
        self.c.call("luch.live.setExpressions",{"revision":7,"expressions":["counter"]})
        self.c.call("continue",{"threadId":1})
        values=[]
        for _ in range(2):
            self.c.call("luch.live.sampleNow")
            batch=self.c.event("luch.live.samples")
            self.assertEqual("RUNNING",batch["rows"][0]["quality"])
            values.append(int(batch["rows"][0]["value"]))
        self.assertGreater(values[1],values[0])
        commands=self.transcript.read_text()
        self.assertNotIn("-exec-interrupt",commands)
        self.assertNotIn("-data-read-memory",commands)
        self.c.call("disconnect")

    def test_fault_flags_and_valid_addresses(self):
        self.c.call("attach",dict(self.config,haltOnAttach=True))
        rows={r["name"]:r["value"] for r in self.c.call("luch.fault.snapshot")["rows"]}
        self.assertIn("FORCED",rows)
        self.assertEqual("Precise data bus error",rows["CFSR[9]"])
        self.assertEqual("0x20000030",rows["BFAR"])
        self.assertNotIn("MMFAR",rows)
        reads=[cmd for cmd in self.transcript.read_text().splitlines() if cmd.startswith("-data-read-memory")]
        self.assertCountEqual([f"-data-read-memory-bytes {addr} 4" for addr in
            ("0xe000ed28","0xe000ed2c","0xe000ed30","0xe000ed24","0xe000ed38")], reads)
        self.c.call("luch.trace.start",{"source":"rtt"},ok=False)
        self.assertNotIn("monitor rtt",self.transcript.read_text())

    def test_running_breakpoint_replacement_and_independent_stop(self):
        c=self.c
        c.call("launch",self.config)
        c.call("configurationDone")
        c.event("stopped")
        c.call("continue")
        c.event("continued")
        src={"path":"main.luch"}
        request={"source":src,"breakpoints":[{"line":74}]}
        bp=c.call("setBreakpoints",request)["breakpoints"][0]
        self.assertTrue(bp["verified"])
        self.assertEqual((74,"main.luch"),(bp["line"],bp["source"]["path"]))
        self.assertEqual("RUNNING",c.call("luch.getTargetState")["state"])
        self.assertEqual(bp,c.call("setBreakpoints",request)["breakpoints"][0])
        self.assertEqual(1,self.transcript.read_text().count("-exec-interrupt"))
        (self.work/"hit-during-interrupt").touch()
        c.call("setBreakpoints",{"source":src,"breakpoints":[]})
        stop=c.event("stopped")
        self.assertEqual(("breakpoint",[7]),(stop["reason"],stop["hitBreakpointIds"]))
        self.assertEqual("HALTED",c.call("luch.getTargetState")["state"])
        self.assertEqual(2,self.transcript.read_text().count("-exec-continue"))
        self.assertIn("-break-delete",self.transcript.read_text())

    def test_managed_trace_setup_stop(self):
        with socket.socket() as s:
            s.bind(("127.0.0.1",0))
            cfg=self.managed(s.getsockname()[1])
        self.c.call("launch",cfg)
        self.assertNotIn("monitor rtt",self.transcript.read_text())
        port=self.c.call("luch.trace.start",{"source":"rtt"})["port"]
        self.c.call("luch.trace.stop")
        self.c.call("luch.trace.start",{"source":"swo","clockHz":16000000,"baud":2000000})
        self.c.call("luch.trace.stop")
        log=self.transcript.read_text()
        self.assertIn(f"monitor rtt server start {port} 0",log)
        self.assertIn(f"monitor rtt server stop {port}",log)
        self.assertIn("-traceclk 16000000 -pin-freq 2000000",log)
        self.assertIn("monitor stm32f4x.tpiu disable",log)

    def test_failed_download_after_progress_reports_gdb_error(self):
        (self.work/"download-error").touch()
        self.c.call("launch",dict(self.config,flashOnLaunch=True,verifyFlash=True,resetMode="system"),
                    ok=False, error_contains="Flash write failed")
        cmds = self.transcript.read_text()
        self.assertEqual(1, cmds.count("monitor reset halt"))
        self.assertNotIn("compare-sections", cmds)
        self.assertNotIn("-exec-continue", cmds)

    def test_failed_verify_cannot_resume(self):
        (self.work/"mismatch").touch()
        self.c.call("launch",dict(self.config,flashOnLaunch=True,verifyFlash=True,resetMode="system"),ok=False)
        self.assertEqual(1, self.transcript.read_text().count("monitor reset halt"))
        self.assertNotIn("-exec-continue",self.transcript.read_text())

    def test_invalid_budget_precedes_server_start(self):
        self.c.call("launch",dict(self.config,flashOnLaunch=True,live={"intervalMs":0}),ok=False)
        self.assertFalse(self.transcript.exists())

    def test_attach_and_svd_read_policy(self):
        c=self.c
        c.call("attach",dict(self.config,haltOnAttach=True))
        c.call("configurationDone")
        c.event("stopped")
        catalog=c.call("luch.sfr.list")
        regs={reg["id"]:reg for reg in catalog["registers"]}
        self.assertEqual([],catalog["warnings"])
        self.assertEqual("",regs["GPIOD.ODR"]["reason"])
        self.assertEqual("0x40020c14",regs["GPIOD.ODR"]["address"])
        self.assertEqual("",regs["GPIOA.ODR"]["reason"])
        self.assertEqual("0x40020c94",regs["GPIOD.BANK1.STATUS"]["address"])
        self.assertTrue(regs["GPIOD.BANK1.STATUS"]["reason"])
        field=c.call("luch.sfr.describe",{"id":"GPIOD.ODR"})["fields"][0]
        self.assertEqual(("DATA",0,4,"On"),(field["name"],field["offset"],field["width"],field["labels"]["1"]))
        c.call("luch.sfr.read",{"id":"GPIOD.BANK1.STATUS"},ok=False)
        c.call("luch.sfr.write",{"id":"GPIOD.ODR","value":1},ok=False)
        self.assertNotIn("-data-read-memory",self.transcript.read_text())
        self.assertEqual("0x00000001",c.call("luch.sfr.read",{"id":"GPIOD.ODR"})["value"])
        c.call("disconnect")
        cmds=self.transcript.read_text()
        self.assertIn("-data-read-memory-bytes 0x40020c14 4",cmds.splitlines())
        self.assertNotIn("monitor reset",cmds)
        self.assertNotIn("-target-download",cmds)

    def test_mixed_w1c_field_is_ineligible_for_read(self):
        self.svd.write_text(SVD.replace("<bitRange>", "<modifiedWriteValues>oneToClear</modifiedWriteValues><bitRange>"))
        self.c.call("attach",dict(self.config,haltOnAttach=True))
        self.c.call("luch.sfr.read",{"id":"GPIOD.ODR"},ok=False)
        self.assertNotIn("-data-read-memory",self.transcript.read_text())

    def test_conflicting_external_sessions_release_kernel_lock(self):
        cfg=dict(self.config,haltOnAttach=True,targetId="test-probe")
        self.c.call("attach",cfg)
        other=Client()
        try:
            other.call("initialize",{})
            other.call("attach",dict(cfg,server=dict(cfg["server"],gdbAddress="127.0.0.1:23340")),ok=False)
        finally: other.close()
        self.c.call("disconnect")
        self.c.proc.wait(timeout=5)
        fresh=Client()
        try:
            fresh.call("initialize",{})
            fresh.call("attach",cfg)
            fresh.call("disconnect")
        finally: fresh.close()


if __name__=="__main__":
    unittest.main(verbosity=2)
