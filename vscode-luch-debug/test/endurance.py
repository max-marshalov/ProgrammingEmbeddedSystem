"""Repeat launch/teardown and run a timed QEMU sampler soak. Linux, no probe."""
import argparse
import json
from pathlib import Path
import statistics
import time
from qemu_session import Client, ELF, LLVM, ROOT


def children(pid):
    result = set()
    for group in Path(f"/proc/{pid}/task").glob("*/children"):
        for child in group.read_text().split():
            if child not in result:
                result.add(child)
                result.update(children(child))
    return result


def run(cycles, seconds, report):
    assert ELF.is_file(), "Run qemu_session.py first to build the fixture"
    result = {"status": "running", "completedCycles": 0, "requestedSeconds": seconds}
    def record():
        if report:
            temporary = report.with_suffix(".tmp")
            temporary.write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
            temporary.replace(report)
    record()
    for index in range(cycles):
        client = Client()
        owned = set()
        try:
            client.call("initialize", {"adapterID": "luch"})
            client.call("launch", dict(program=str(ELF), cwd=str(ROOT),
                server=dict(kind="qemu", mode="managed", llvmBin=LLVM), live={"intervalMs":200}))
            client.call("configurationDone")
            client.event("stopped")
            owned = children(client.proc.pid)
            if index == cycles-1 and seconds:
                client.call("luch.live.setExpressions", {"revision":1,"expressions":["counter","sample.signed","counter*2"]})
                client.call("luch.live.subscribe", {"consumerId":"view"})
                client.call("continue")
                start = last = time.monotonic()
                gaps, counter, iterations = [], None, 0
                while time.monotonic()-start < seconds:
                    sample = client.event("luch.live.samples",lambda b:b["state"]=="RUNNING")
                    now = time.monotonic()
                    iterations += 1
                    value = int(sample["rows"][0]["value"])
                    assert value != counter and int(sample["rows"][2]["value"]) == (2*value & 0xffffffff), sample
                    assert sample["reads"] == 2
                    gaps.append(now-last)
                    last, counter = now, value
                    assert not any(m.get("event")=="stopped" for m in client.pending)
                    if iterations == 1 or iterations % 300 == 0:
                        result.update(samples=iterations, elapsedSeconds=round(now-start, 3))
                        status = Path(f"/proc/{client.proc.pid}/status").read_text()
                        rss = int(next(line.split()[1] for line in status.splitlines() if line.startswith("VmRSS:")))
                        result.update(adapterRssKiB=rss, peakObservedRssKiB=max(rss, result.get("peakObservedRssKiB", 0)))
                        record()
                client.call("pause")
                client.event("stopped")
                print(f"{iterations} batches in {last-start:.1f}s; median interval {statistics.median(gaps):.3f}s; max {max(gaps):.3f}s",flush=True)
                result.update(samples=iterations, elapsedSeconds=round(last-start, 3),
                              medianIntervalMs=round(1000*statistics.median(gaps), 2),
                              maxIntervalMs=round(1000*max(gaps), 2))
            client.call("disconnect")
        finally:
            client.close()
        assert not [p for p in owned if Path("/proc",p).exists()], "Owned child survived disconnect"
        result.update(completedCycles=index+1)
        record()
        if (index+1)%10 == 0 or index==cycles-1: print(f"{index+1}/{cycles} cycles clean",flush=True)
    result["status"] = "passed"
    record()


if __name__=="__main__":
    parser=argparse.ArgumentParser()
    parser.add_argument("--cycles",type=int,default=30)
    parser.add_argument("--seconds",type=int,default=3600)
    parser.add_argument("--report", type=Path, help="Store progress and final results as JSON")
    args=parser.parse_args()
    run(args.cycles,args.seconds,args.report)
