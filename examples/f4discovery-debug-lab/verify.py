"""Exercise the built flash ELF through the Kotlin adapter and an isolated QEMU."""
import argparse
import base64
from pathlib import Path
import socket
import subprocess
import sys
import tempfile

here = Path(__file__).resolve().parent
sys.path.insert(0, str(here.parents[1] / "vscode-luch-debug/test"))
from qemu_session import Client


def verify(c, elf, endpoint, svd, download):
    source = here / "main.luch"
    line = next(i for i, s in enumerate(source.read_text().splitlines(), 1) if "history[slot] =" in s)
    c.call("initialize", {"adapterID": "luch"})
    # QEMU's remote stub accepts real GDB downloads. Exercise the adapter's
    # flash launch path there, omitting the OpenOCD-specific monitor reset.
    cfg = dict(program=str(elf), cwd=str(here), device="STM32F407VG",
               server=dict(kind="openocd" if download else "qemu", mode="external", gdbAddress=endpoint))
    if svd:
        cfg["svdPath"] = str(svd.resolve())
    if download:
        c.call("launch", dict(cfg, flashOnLaunch=True, verifyFlash=True, runToEntryPoint="demo_ready"))
    else:
        c.call("attach", dict(cfg, haltOnAttach=True))
    c.call("configurationDone")
    initial = c.event("stopped")

    def resume_to_break():
        c.call("continue")
        hit = c.event("stopped")
        assert hit["reason"] == "breakpoint", hit
        return c.call("stackTrace", {"threadId": hit["threadId"]})["stackFrames"]

    def functions(*names):
        response = c.call("setFunctionBreakpoints", {"breakpoints": [{"name": n} for n in names]})
        assert all(bp["verified"] for bp in response["breakpoints"]), response

    def address(symbol):
        return c.call("luch.memory.resolve", {"symbol": symbol})["address"]

    def read(symbol, count):
        reply = c.call("readMemory", {"memoryReference": address(symbol), "count": count})
        return base64.b64decode(reply["data"])

    def write(symbol, data):
        state = c.call("luch.getTargetState")
        c.call("luch.memory.write", dict(address=address(symbol), hex=data, confirmed=True,
               generation=state["generation"], stopEpoch=state["stopEpoch"]))

    if download:
        frames = c.call("stackTrace", {"threadId": initial["threadId"]})["stackFrames"]
        assert frames[0]["name"] == "demo_ready", frames
        functions("Default_Handler")
    else:
        functions("demo_ready", "Default_Handler")
        assert resume_to_break()[0]["name"] == "demo_ready"
    assert read("rtt.id[0]", 16).rstrip(b"\0") == b"SEGGER RTT"
    assert read("scratch[0]", 4) == bytes.fromhex("44332211")
    write("scratch[0]", "78563412")
    assert read("scratch[0]", 4) == bytes.fromhex("78563412")

    bp = c.call("setBreakpoints", {"source": {"path": str(source)}, "breakpoints": [{"line": line}]})
    assert bp["breakpoints"][0]["verified"], bp
    c.call("luch.live.setExpressions", {"revision": 1, "expressions": [
        "counter", "signal.signed_value", "signal.level", "signal.high", "wide_counter", "history[0]", "counter*2"]})
    for tick in (1, 2):
        frames = resume_to_break()
        assert frames[0]["line"] == line and frames[1]["name"] == "producer", frames
        assert int(c.call("evaluate", dict(expression="slot", frameId=frames[0]["id"]))["result"]) == tick-1
        c.call("luch.live.sampleNow")
        rows = {r["expression"]: r["value"] for r in c.event("luch.live.samples")["rows"]}
        assert int(rows["counter"]) == tick and int(rows["counter*2"]) == tick*2
        assert int(rows["signal.signed_value"]) == tick-8 and float(rows["signal.level"]) == (tick-8)/2
        assert rows["signal.high"] == ("true" if tick == 1 else "false")
        assert int(rows["wide_counter"]) == 2**53 + tick-1 and int(rows["history[0]"]) == (0 if tick == 1 else -7)

    snapshot = c.call("luch.rtos.snapshot")
    producer, consumer = snapshot["tasks"]
    assert (producer["state"], producer["priority"], consumer["state"], consumer["priority"]) == ("RUNNING", 2, "READY", 1)
    assert snapshot["resources"] == [{"id": 1, "owner": 1}]
    regs = {r["name"].lower(): r["value"] for r in c.call("luch.registers.list")["registers"]}
    assert producer["stack_low"] <= int(regs["sp"], 0) < producer["stack_high"] <= consumer["stack_low"]
    assert c.call("disassemble", dict(memoryReference=frames[0]["instructionPointerReference"], instructionCount=1))["instructions"][0]["instructionBytes"]
    if svd:
        assert c.call("luch.sfr.describe", {"id": "GPIOD.ODR"})["fields"]
    assert read("rtt_bytes[0]", 14) == b"tick=00000001\n"
    assert int.from_bytes(read("rtt.up.wr", 4), "little") == 14
    display_line = next(i for i, s in enumerate(source.read_text().splitlines(), 1) if "@write_volatile_u32(0x40020C18" in s)
    bp = c.call("setBreakpoints", {"source": {"path": str(source)}, "breakpoints": [{"line": display_line}]})
    assert bp["breakpoints"][0]["verified"], bp
    frame = resume_to_break()[0]
    assert frame["name"] == "display" and frame["line"] == display_line, frame
    snapshot = c.call("luch.rtos.snapshot")
    assert [(t["id"], t["state"]) for t in snapshot["tasks"]] == [(1, "READY"), (2, "RUNNING")], snapshot
    assert snapshot["resources"] == [{"id": 1, "owner": 2}], snapshot
    write("fault_request", "01000000")
    c.call("setBreakpoints", {"source": {"path": str(source)}, "breakpoints": []})
    resume_to_break()
    fault = {r["name"]: r["value"] for r in c.call("luch.fault.snapshot")["rows"]}
    assert "FORCED" in fault and "CFSR[16]" in fault, fault
    c.call("disconnect")
    print(f"PASS: flash ELF, main.luch:{line} and {display_line}, mutex owners 1 and 2, real stacks, samples, SRAM, RTT and HardFault")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--svd", type=Path)
    parser.add_argument("--download", action="store_true", help="load and verify the ELF over GDB before reaching demo_ready")
    args = parser.parse_args()
    elf = here / "build/debug-lab.elf"
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        endpoint = "127.0.0.1:" + str(sock.getsockname()[1])
    with tempfile.TemporaryDirectory() as work:
        kernel = elf
        if args.download:
            # Start with erased flash so gaps between GDB downloads retain 0xff.
            binary = elf.with_suffix(".bin").read_bytes()
            kernel = Path(work) / "erased.bin"
            kernel.write_bytes(binary[:8] + b"\xff" * (len(binary) - 8))
        with subprocess.Popen(["qemu-system-arm", "-M", "netduinoplus2", "-kernel", str(kernel), "-S",
                               "-display", "none", "-serial", "none", "-monitor", "none", "-gdb", "tcp:"+endpoint]) as qemu:
            client = None
            try:
                client = Client()
                verify(client, elf, endpoint, args.svd, args.download)
            finally:
                qemu.terminate()
                if client:
                    client.close()
