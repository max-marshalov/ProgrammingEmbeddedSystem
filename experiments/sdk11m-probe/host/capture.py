#!/usr/bin/env python3
"""Захват UART6 (виртуальный COM SDK-1.1M) без pyserial.

Открывает tty в raw-режиме на 115200 8N1 и пишет всё принятое в stdout.
Скорость задаётся termios, поэтому скрипт не зависит от stty и pyserial.
"""

import argparse
import os
import select
import sys
import termios
import time
import tty


def main() -> int:
    p = argparse.ArgumentParser()
    p.add_argument("port", help="например /dev/ttyUSB1")
    p.add_argument("seconds", type=float, nargs="?", default=20.0)
    args = p.parse_args()

    fd = os.open(args.port, os.O_RDONLY | os.O_NOCTTY)
    try:
        attrs = termios.tcgetattr(fd)
        tty.setraw(fd)
        speed = termios.B115200
        attrs[4] = speed
        attrs[5] = speed
        termios.tcsetattr(fd, termios.TCSANOW, attrs)
        termios.tcflush(fd, termios.TCIFLUSH)

        end = time.monotonic() + args.seconds
        out = sys.stdout.buffer
        while time.monotonic() < end:
            ready, _, _ = select.select([fd], [], [], 0.2)
            if ready:
                data = os.read(fd, 4096)
                if not data:
                    break
                out.write(data)
                out.flush()
    finally:
        os.close(fd)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
