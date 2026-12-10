#!/usr/bin/env python3
"""Debug a Luch QEMU firmware ELF using its matching BIN, GDB and netduinoplus2."""

import argparse
from contextlib import contextmanager
import json
import os
from pathlib import Path
import re
import shutil
import signal
import socket
import struct
import subprocess
import sys
import tempfile
import time


HOST = "127.0.0.1"
RAM = 0x20000000
RAM_SIZE = 128 * 1024


def tool(name):
    executable = shutil.which(str(name))
    if not executable:
        raise ValueError(f"Executable not found: {name}")
    return str(Path(executable).resolve())


def prepare_image(elf, binary, work, objcopy):
    """Keep immutable inputs for this session, including the symbols used by GDB."""
    snapshot = work / "symbols.elf"
    image = work / "firmware.bin"
    shutil.copyfile(elf, snapshot)
    with binary.open("rb") as stream:
        supplied = stream.read(RAM_SIZE + 1)
    if not 8 <= len(supplied) <= RAM_SIZE:
        raise ValueError("BIN size is outside the QEMU RAM image limits")
    with snapshot.open("rb") as stream:
        header = stream.read(52)
        if (len(header) != 52 or header[:6] != b"\x7fELF\x01\x01"
                or struct.unpack_from("<HH", header, 16) != (2, 40)):
            raise ValueError(f"Expected a 32-bit little-endian executable ARM ELF: {elf}")
        entry, offsets = struct.unpack_from("<II", header, 24)
        stride, count = struct.unpack_from("<HH", header, 42)
        if stride != 32:
            raise ValueError("Invalid ARM ELF program header size")
        stream.seek(offsets)
        table = stream.read(stride * count)
        if len(table) != stride * count:
            raise ValueError("Incomplete ELF program header table")
        ranges = [(address, address + size) for kind, _, _, address, size, _, _, _
                  in struct.iter_unpack("<8I", table) if kind == 1 and size]
        if not ranges or min(start for start, _ in ranges) != RAM or max(end for _, end in ranges) > RAM + len(supplied):
            raise ValueError("ELF load addresses do not fit the QEMU BIN at 0x20000000")
    stack, reset = struct.unpack_from("<II", supplied)
    if stack != RAM + RAM_SIZE or reset != entry or not reset & 1 or not RAM <= (entry & ~1) < RAM + len(supplied):
        raise ValueError("BIN reset/stack vectors do not match a Luch --profile qemu ELF")
    subprocess.run([objcopy, "-O", "binary", snapshot, image], check=True, timeout=30)
    if image.stat().st_size != len(supplied) or image.read_bytes() != supplied:
        raise ValueError("BIN bytes do not match the ELF; supply artifacts from the same build")
    return snapshot


def qmp_message(stream):
    deadline = time.monotonic() + 5
    while time.monotonic() < deadline:
        line = stream.readline(65537)
        if not line:
            raise RuntimeError("QEMU closed its QMP channel during startup")
        if len(line) > 65536:
            raise RuntimeError("Oversized QMP message")
        message = json.loads(line)
        if not isinstance(message, dict):
            raise RuntimeError("Expected a QMP object")
        if "event" not in message:
            return message
    raise TimeoutError("Timed out waiting for a QMP reply")


def gdb_port(server, qemu):
    # QEMU connects back to our already-bound monitor socket. Ask QEMU for the
    # GDB listener it actually bound, avoiding a reserve/close/rebind port race.
    server.settimeout(0.1)
    deadline = time.monotonic() + 10
    while True:
        if qemu.poll() is not None:
            raise RuntimeError(f"QEMU exited during startup (status {qemu.returncode})")
        if time.monotonic() >= deadline:
            raise TimeoutError("Timed out waiting for QEMU's QMP connection")
        try:
            connection, _ = server.accept()
            break
        except socket.timeout:
            pass
    with connection, connection.makefile("rb") as stream:
        connection.settimeout(5)
        if "QMP" not in qmp_message(stream):
            raise RuntimeError("Invalid QMP greeting")
        for command in ("qmp_capabilities", "query-chardev"):
            connection.sendall(json.dumps({"execute": command}).encode("ascii") + b"\n")
            reply = qmp_message(stream)
            if "return" not in reply:
                raise RuntimeError(f"QEMU rejected {command}: {reply}")
        devices = reply["return"]
        if not isinstance(devices, list):
            raise RuntimeError("Expected a device list from query-chardev")
        for device in devices:
            if not isinstance(device, dict) or not all(isinstance(device.get(k), str) for k in ("label", "filename")):
                raise RuntimeError("Invalid device in query-chardev reply")
            if device["label"] == "luch-gdb":
                endpoint = re.search(r"tcp:127\.0\.0\.1:(\d+)(?:,|$)", device["filename"])
                if endpoint:
                    return int(endpoint[1])
        raise RuntimeError("QEMU did not report its loopback GDB listener")


@contextmanager
def emulator(qemu, work, requested_port, *, inspect_port=None):
    with socket.socket() as monitor:
        monitor.bind((HOST, 0))
        monitor.listen(1)
        command = [qemu, "-M", "netduinoplus2", "-display", "none", "-serial", "none",
                   "-monitor", "none", "-S", "-qmp", f"tcp:{HOST}:{monitor.getsockname()[1]}",
                   "-chardev", f"socket,id=luch-gdb,host={HOST},port={requested_port},server=on,wait=off,nodelay=on",
                   "-gdb", "chardev:luch-gdb",
                   "-device", "loader,file=firmware.bin,addr=0,force-raw=on",
                   "-device", f"loader,file=firmware.bin,addr={RAM:#x},force-raw=on"]
        # Isolate the emulator from terminal Ctrl+C handling in GDB.
        if inspect_port is not None:
            # The IDE owns an already-bound loopback listener for QMP inspection.
            command.extend(["-qmp", f"tcp:{HOST}:{inspect_port}"])
        group = ({"creationflags": subprocess.CREATE_NEW_PROCESS_GROUP} if os.name == "nt"
                 else {"start_new_session": True})
        with subprocess.Popen(command, cwd=work, stdin=subprocess.DEVNULL,
                              stdout=subprocess.DEVNULL, **group) as process:
            try:
                port = gdb_port(monitor, process)
                if requested_port and port != requested_port:
                    raise RuntimeError(f"QEMU bound port {port}, expected {requested_port}")
                yield process, port
            finally:
                if process.poll() is None:
                    process.terminate()
                    try:
                        process.wait(timeout=5)
                    except subprocess.TimeoutExpired:
                        process.kill()


def run_debugger(args, snapshot, port):
    command = [args.gdb, "-nx", "-q", "-iex", "set auto-load off"]
    if args.mi:
        command.append("--interpreter=mi2")
    if args.batch:
        command.append("--batch")
    if args.rtos:
        command.extend(["-x", str(Path(__file__).with_name("luch_rtos_gdb.py").resolve())])
    connect = f"target remote {HOST}:{port}"
    if args.batch:
        # A failed connect aborts its command file but GDB still processes
        # later -x arguments. Guard the user's script with an explicit exit.
        session = snapshot.with_name("session.gdb")
        session.write_text(f"set $luch_connected = 0\n{connect}\nset $luch_connected = 1\n", encoding="ascii")
        guard = snapshot.with_name("require-connection.gdb")
        guard.write_text("if !$luch_connected\n  quit 1\nend\n", encoding="ascii")
        command += [str(snapshot), "-x", str(session), "-x", str(guard), "-x", str(args.batch.resolve())]
    else:
        command += [str(snapshot), "-ex", connect]
    with subprocess.Popen(command) as process:
        # GDB owns interrupts from the interactive terminal. Preserve Ctrl+C
        # for the wrapper in --batch/--serve and restore it on every exit.
        old_handler = signal.getsignal(signal.SIGINT)
        if not args.batch:
            signal.signal(signal.SIGINT, lambda *_: None)
        try:
            return process.wait(timeout=args.timeout if args.batch else None)
        finally:
            signal.signal(signal.SIGINT, old_handler)
            if process.poll() is None:
                process.kill()


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("elf", type=Path, help="ELF from luch --profile qemu -g")
    parser.add_argument("--bin", type=Path, help="matching BIN (default: sibling of ELF)")
    parser.add_argument("--llvm-bin", type=Path, default=os.getenv("LUCH_LLVM_BIN"),
                        help="directory containing llvm-objcopy (default: LUCH_LLVM_BIN or PATH)")
    parser.add_argument("--qemu", default=os.getenv("LUCH_QEMU", "qemu-system-arm"))
    parser.add_argument("--gdb", default=os.getenv("LUCH_GDB", "gdb-multiarch"))
    parser.add_argument("--rtos", action="store_true", help="load Luch RTOS diagnostic commands in a Python-enabled GDB")
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--batch", type=Path, metavar="SCRIPT", help="run a GDB command file and exit")
    mode.add_argument("--mi", action="store_true", help="use GDB/MI2 on stdin/stdout")
    mode.add_argument("--serve", type=int, metavar="PORT", help="serve an external debugger on loopback until interrupted (0: automatic port)")
    parser.add_argument("--timeout", type=int, default=60, help="batch session time limit in seconds")
    parser.add_argument("--inspect-port", type=int, help="with --serve, connect private QMP to an IDE loopback listener")
    args = parser.parse_args(argv)
    if args.inspect_port is not None and (args.serve is None or not 1 <= args.inspect_port <= 65535):
        parser.error("--inspect-port requires --serve and a port in 1..65535")
    if args.serve is not None and not 0 <= args.serve <= 65535:
        parser.error("--serve requires a port in 0..65535")
    if args.timeout <= 0:
        parser.error("--timeout must be positive")
    if args.batch and not args.batch.is_file():
        parser.error(f"GDB command file not found: {args.batch}")

    qemu = tool(args.qemu)
    objcopy = tool(Path(args.llvm_bin) / "llvm-objcopy" if args.llvm_bin else "llvm-objcopy")
    if args.serve is None:
        args.gdb = tool(args.gdb)
    with tempfile.TemporaryDirectory(prefix="luch-debug-") as directory:
        work = Path(directory)
        snapshot = prepare_image(args.elf, args.bin or args.elf.with_suffix(".bin"), work, objcopy)
        with emulator(qemu, work, args.serve or 0, inspect_port=args.inspect_port) as (process, port):
            if args.serve is not None:
                print(f"GDB server: {HOST}:{port}\nELF: {snapshot}", flush=True)
                if args.rtos:
                    extension = Path(__file__).with_name("luch_rtos_gdb.py").resolve().as_posix()
                    print(f"In the external GDB: python import runpy; runpy.run_path({ascii(extension)})", flush=True)
                return process.wait()
            return run_debugger(args, snapshot, port)


if __name__ == "__main__":
    def stop(signum, _frame):
        raise SystemExit(128 + signum)

    signal.signal(signal.SIGTERM, stop)
    if hasattr(signal, "SIGBREAK"):
        signal.signal(signal.SIGBREAK, stop)
    try:
        sys.exit(main())
    except KeyboardInterrupt:
        sys.exit(130)
    except (OSError, ValueError, RuntimeError, subprocess.SubprocessError) as error:
        sys.exit(f"luch-debug: {error}")
