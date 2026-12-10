#!/usr/bin/env python3
"""Loopback-only stand-in for an owned OpenOCD child."""
import json
import os
from pathlib import Path
import re
import socket
import sys
import threading

def tcl(port):
    with socket.socket() as server:
        server.bind(("127.0.0.1", port))
        server.listen()
        print(f"Info : Listening on port {port} for tcl connections", flush=True)
        with server.accept()[0] as peer:
            samples = 0
            while True:
                data = bytearray()
                while (b := peer.recv(1)) and b != b"\x1a":
                    data.extend(b)
                if not b:
                    return
                expected = rb"stm32f4x\.cpu read_memory 0x2[0-9a-f]{7} 8 4"
                if not re.fullmatch(expected, data):
                    message = f"Expected {expected!r}, received {bytes(data)!r}"
                    print(message, flush=True)
                    peer.sendall(message.encode() + b"\x1a")
                    return
                samples += 1
                peer.sendall(f"0x{samples & 255:02x} 0x00 0x00 0x00\x1a".encode())

port = int(re.search(r"gdb_port (\d+)", " ".join(sys.argv[1:])).group(1))
tcl_port = re.search(r"tcl_port (\d+)", " ".join(sys.argv[1:]))
if Path("probe-error").exists():
    print("Error: open failed (unable to open device)", flush=True)
    sys.exit(1)
if tcl_port:
    worker = threading.Thread(target=tcl, args=(int(tcl_port[1]),), daemon=True)
    worker.start()
    if Path("tcl-only").exists():
        worker.join()
        sys.exit(0)
with socket.socket() as listener:
    listener.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    listener.bind(("127.0.0.1", port))
    listener.listen()
    Path("openocd.json").write_text(json.dumps({"pid": os.getpid(), "args": sys.argv[1:]}))
    print(f"Info : Listening on port {port} for gdb connections", flush=True)
    while True:
        listener.accept()[0].close()
