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

    def counter(name, reply):
        match = re.search(rf"\b{name}=(\d+)\b", reply)
        if not match:
            raise ValueError(f"Missing {name} in {reply!r}")
        return int(match[1])

    def events(reply):
        return re.findall(r"task=(\d+) prio=(\d+) (\w+)", reply)

    def expect(ok, message):
        if not ok:
            raise ValueError(message)

    def checked(command):
        reply = send(command)
        expect(reply.partition("\n")[0].strip() == "OK", f"{command}: {reply}")
        return reply

    expect("TOTAL 12/12 PASS" in send("V"), "incomplete boot checks")
    checked("M")
    baseline = events(checked("U"))
    checked("M")
    donation = checked("H")
    expect(counter("effective", donation) == 5
           and ("4", "5", "WAIT_LOCK") in events(donation), f"no priority donation: {donation}")
    inherited = events(checked("U"))
    expect(baseline == [("5","16","LOCKED"), ("8","9","MEDIUM_RUN"),
                        ("5","16","LOW_RUN"), ("5","16","RELEASED")], "baseline dispatch")
    expect(inherited == [("5","16","LOCKED"), ("4","5","WAIT_LOCK"), ("5","5","LOW_RUN"),
                         ("4","5","ACQUIRED"), ("8","9","MEDIUM_RUN"),
                         ("5","16","RELEASED")], "inherited dispatch")
    expect(events(checked("F")) == [(t,"2","RUN") for t in ("2","3","2","3")], "yield order")
    expect(events(checked("S"))[-1:] == [("3","2","WAIT_SEM")], "semaphore did not block")
    expect(events(checked("G"))[-1:] == [("3","2","GOT_PERMIT")], "missing semaphore wake")
    for _ in range(2):
        irq = checked("I")
        expect("IRQ vector=15 woke task=2" in irq and 10 <= counter("delta", irq) < 30,
               f"IRQ handoff: {irq}")
    expect("wraps=5 elapsed ticks=5" in send("C"), "delayed ticks")
    expect([send(c) for c in ("+A","+B","+C","-","-","-")] ==
           ["OK","OK","WOULD_BLOCK","FIFO value=65","FIFO value=66","EMPTY"], "FIFO contents")
    before = counter("timer_drops", send("D"))
    expect("TIMER ON" in send("T"), "timer was already running")
    try:
        time.sleep(3.3)
    finally:
        send("T")
    after = counter("timer_drops", send("D"))
    expect(after > before and [send("-") for _ in range(3)] ==
           ["FIFO value=305419896","FIFO value=305419896","EMPTY"], "periodic queue overflow")
    tokens = []
    for char in "AZ":
        reply = send("!" + char)
        expect(f"RX={ord(char)} WORKER={ord(char)+1}" in reply and
               "effective_at_accept=2" in reply, "worker response")
        tokens.append(counter("generation", reply))
    expect(tokens[0] != tokens[1], "reused request generation")
    print("Verified: baseline and inherited dispatch order, IPC and time.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("port", help="e.g. COM10 or /dev/ttyUSB1")
    args = parser.parse_args()
    with serial.Serial(args.port, 115200, timeout=3, write_timeout=3) as port:
        port.reset_input_buffer()
        verify(port)
