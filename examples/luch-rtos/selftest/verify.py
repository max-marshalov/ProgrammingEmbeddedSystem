"""Verify the SDK1 terminal experiments after loading a fresh image."""
import argparse
import re
import time

import serial


def verify(port):
    def send(command):
        port.write(command.encode("ascii"))
        raw = port.read_until(b"\r\n> ")
        if not raw.endswith(b"\r\n> "):
            raise RuntimeError(f"No complete response to {command!r}: {raw!r}")
        reply = raw[:-2].decode("ascii").strip()
        print(f"> {command}\n{reply}")
        if "FAIL" in reply:
            raise ValueError(f"{command}: firmware reported a failure")
        return reply

    def events(reply):
        return re.findall(r"task=(\d+) prio=(\d+) (\w+)", reply)

    def expect(ok, message):
        if not ok:
            raise ValueError(message)

    expect("TOTAL 12/12 PASS" in send("V"), "incomplete boot checks")
    send("M")
    baseline = events(send("U"))
    send("M")
    expect("effective=5" in send("H"), "no priority donation")
    inherited = events(send("U"))
    expect(baseline == [("5","16","LOCKED"), ("8","9","MEDIUM_RUN"),
                        ("5","16","LOW_RUN"), ("5","16","RELEASED")], "baseline dispatch")
    expect(inherited == [("5","16","LOCKED"), ("4","5","WAIT_LOCK"), ("5","5","LOW_RUN"),
                         ("4","5","ACQUIRED"), ("8","9","MEDIUM_RUN"),
                         ("5","16","RELEASED")], "inherited dispatch")
    expect(events(send("F")) == [(t,"2","RUN") for t in ("2","3","2","3")], "yield order")
    expect(events(send("S"))[-1] == ("3","2","WAIT_SEM"), "semaphore did not block")
    expect(events(send("G"))[-1] == ("3","2","GOT_PERMIT"), "missing semaphore wake")
    expect("IRQ vector=15 woke task=2" in send("I"), "IRQ handoff")
    expect("wraps=5 elapsed ticks=5" in send("C"), "delayed ticks")
    expect([send(c) for c in ("+A","+B","+C","-","-","-")] ==
           ["OK","OK","WOULD_BLOCK","FIFO value=65","FIFO value=66","EMPTY"], "FIFO contents")
    before = int(re.search(r"timer_drops=(\d+)", send("D"))[1])
    expect("TIMER ON" in send("T"), "timer was already running")
    try:
        time.sleep(3.3)
    finally:
        send("T")
    after = int(re.search(r"timer_drops=(\d+)", send("D"))[1])
    expect(after > before and [send("-") for _ in range(3)] ==
           ["FIFO value=305419896","FIFO value=305419896","EMPTY"], "periodic queue overflow")
    tokens = []
    for char in "AZ":
        reply = send("!" + char)
        expect(f"RX={ord(char)} WORKER={ord(char)+1}" in reply and
               "effective_at_accept=2" in reply, "worker response")
        tokens.append(re.search(r"generation=(\d+)", reply)[1])
    expect(tokens[0] != tokens[1], "reused request generation")
    print("Verified: baseline and inherited dispatch order, IPC and time.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("port", help="e.g. COM10 or /dev/ttyUSB1")
    args = parser.parse_args()
    with serial.Serial(args.port, 115200, timeout=3, write_timeout=3) as port:
        port.reset_input_buffer()
        verify(port)
