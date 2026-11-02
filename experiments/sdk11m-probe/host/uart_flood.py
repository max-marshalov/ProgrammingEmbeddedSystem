#!/usr/bin/env python3
"""Duplex UART helper for 14_critical_uart.

Reads target lines, sends 500 bytes when it sees short_ready/long_ready,
and exits on DONE. Raw 115200 8N1, no flow control.
"""

import os
import select
import sys
import termios
import time

PORT = sys.argv[1] if len(sys.argv) > 1 else (
    "/dev/serial/by-id/usb-LMT_Ltd._SDK_1.1M_Debugger-if01-port0"
)
TIMEOUT = float(sys.argv[2]) if len(sys.argv) > 2 else 40.0
PAYLOAD = b"A" * 500


def configure(fd: int) -> None:
    attrs = termios.tcgetattr(fd)
    attrs[0] = 0
    attrs[1] = 0
    attrs[2] = termios.CLOCAL | termios.CREAD | termios.CS8
    attrs[3] = 0
    attrs[4] = termios.B115200
    attrs[5] = termios.B115200
    attrs[6][termios.VMIN] = 0
    attrs[6][termios.VTIME] = 0
    termios.tcsetattr(fd, termios.TCSANOW, attrs)


def main() -> int:
    fd = os.open(PORT, os.O_RDWR | os.O_NOCTTY | os.O_NONBLOCK)
    try:
        configure(fd)
        termios.tcflush(fd, termios.TCIOFLUSH)
        buf = b""
        sent_short = sent_long = False
        deadline = time.monotonic() + TIMEOUT
        while time.monotonic() < deadline:
            ready, _, _ = select.select([fd], [], [], 0.2)
            if ready:
                try:
                    chunk = os.read(fd, 4096)
                except BlockingIOError:
                    chunk = b""
                if chunk:
                    buf += chunk
                    while b"\n" in buf:
                        line, buf = buf.split(b"\n", 1)
                        text = line.decode("ascii", "replace")
                        print(text, flush=True)
                        if "short_ready" in text and not sent_short:
                            os.write(fd, PAYLOAD)
                            print("HOST sent short 500", flush=True)
                            sent_short = True
                        elif "long_ready" in text and not sent_long:
                            os.write(fd, PAYLOAD)
                            print("HOST sent long 500", flush=True)
                            sent_long = True
                        elif "DONE" in text:
                            return 0
            if sent_short and sent_long and b"DONE" in buf:
                return 0
        print("HOST timeout", flush=True)
        return 1
    finally:
        os.close(fd)


if __name__ == "__main__":
    raise SystemExit(main())
