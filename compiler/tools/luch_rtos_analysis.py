#!/usr/bin/env python3
"""Replay a Luch RTOS HALT capture on the host. All durations are clock ticks."""

import argparse
from collections import Counter
import json
from pathlib import Path
import sys


MASK = 0xffffffff
HALF_RANGE = 1 << 31


def word(number, field):
    if type(number) is not int or not 0 <= number <= MASK:
        raise ValueError(f"{field} must be an unsigned 32-bit integer")
    return number


def rows_by_id(snapshot, table):
    rows = {}
    for row in snapshot[table]:
        ident = word(row["id"], "id")
        if not ident or ident in rows:
            raise ValueError(f"zero or duplicate {table} ID {ident}")
        rows[ident] = dict(row)
    return rows


def scheduler_tasks(snapshot):
    # context() publishes SP and stack bounds outside the event stream.
    # Reconstruct only fields that the recorded transitions maintain.
    fields = ("id", "state", "base_priority", "priority", "wait", "wait_kind", "timeout")
    return {ident: {key: row[key] for key in fields if key in row}
            for ident, row in rows_by_id(snapshot, "tasks").items()}


def wait_cycles(tasks, resources):
    """Each task can be blocked on one exclusive mutex. BLOCK has no such guarantee."""
    waits = {}
    for task in tasks.values():
        if task["state"] != "BLOCKED" or task.get("wait_kind") != 8:
            continue
        resource = resources.get(task["wait"])
        if resource and resource["owner"] in tasks:
            waits[task["id"]] = resource["owner"]
    visited = set()
    cycles = {}
    for start in waits:
        path = {}
        task = start
        while task in waits and task not in visited:
            if task in path:
                members = list(path)[path[task]:]
                pivot = members.index(min(members))
                members = tuple(members[pivot:] + members[:pivot])
                kind = "wait_cycle" if any(tasks[t]["timeout"] for t in members) else "deadlock"
                cycles[(kind, members)] = [tasks[t]["wait"] for t in members]
                break
            path[task] = len(path)
            task = waits[task]
        visited.update(path)
    return cycles


class Replay:
    def __init__(self, capture):
        self.capture = capture
        self.known = False
        self.tick = None
        self.seq = None
        self.elapsed = 0
        self.timeline = []
        self.diagnostics = []
        self.task_ticks = Counter()
        self.isr_ticks = Counter()
        self.isr_entries = Counter()
        self.critical_ticks = 0
        self.critical_max = 0
        self.ready_latencies = []
        self.job_times = []
        self.jitter = []
        self.cycles = set()
        self.policy = capture.get("scheduler_policy")
        if self.policy not in (None, "fixed-priority-preemptive"):
            raise ValueError(f"unsupported scheduler_policy {self.policy!r}")
        self.threshold = capture.get("ready_threshold")
        if self.threshold is not None:
            word(self.threshold, "ready_threshold")
        periods = capture.get("periods", {})
        if not isinstance(periods, dict):
            raise ValueError("periods must be an object mapping task IDs to periods")
        self.periods = {int(task): word(period, "period") for task, period in periods.items()}

    def finding(self, kind, **evidence):
        self.diagnostics.append(dict(kind=kind, tick=self.tick, seq=self.seq, **evidence))

    def baseline(self, snapshot):
        self.tick = word(snapshot["tick"], "snapshot.tick")
        self.current = word(snapshot["current"], "snapshot.current")
        self.tasks = scheduler_tasks(snapshot)
        self.resources = rows_by_id(snapshot, "resources")
        self.last_task_id = max(self.tasks, default=0)
        self.last_resource_id = max(self.resources, default=0)
        if self.current and self.current not in self.tasks:
            raise ValueError("snapshot current task is missing")
        self.isrs = list(snapshot.get("isr_stack", []))
        self.depth = word(snapshot.get("critical_depth", 0), "critical_depth")
        self.critical_since = None
        self.pending = {}
        self.last_release = {}
        self.ready = {t: (self.elapsed, False) for t, row in self.tasks.items()
                      if row["state"] == "READY"}
        self.delayed = set()
        self.known = True
        self.cycles = set()
        self.check_cycles()

    def check_cycles(self, final=None):
        if final is None:
            tasks, resources = self.tasks, self.resources
        else:
            tasks, resources = rows_by_id(final, "tasks"), rows_by_id(final, "resources")
        cycles = wait_cycles(tasks, resources)
        for (kind, members), mutexes in cycles.items():
            if (kind, members) not in self.cycles:
                self.finding(kind, tasks=list(members), mutexes=mutexes,
                             source="halt" if final is not None else "trace")
        self.cycles = set(cycles)

    def gap(self, reason, since=None):
        self.known = False
        self.cycles.clear()
        self.finding("trace_gap", reason=reason)
        entry = dict(actor="unknown", start=self.tick, seq=self.seq, reason=reason)
        if since is not None:
            entry.update(start=since, end=self.tick)
        self.timeline.append(entry)

    def interval(self, start, duration):
        if not duration:
            return
        irq = bool(self.isrs)
        actor = self.isrs[-1] if irq else self.current
        ticks = self.isr_ticks if irq else self.task_ticks
        ticks[actor] += duration
        self.timeline.append(dict(start=start, end=self.tick, ticks=duration,
                                  actor="isr" if irq else "task", id=actor))
        if self.depth:
            self.critical_ticks += duration
        if not irq and self.current and self.tasks[self.current]["state"] == "RUNNING":
            medium = self.tasks[self.current]
            for waiter in self.tasks.values():
                if waiter["state"] != "BLOCKED" or waiter.get("wait_kind") != 8:
                    continue
                mutex = self.resources.get(waiter["wait"])
                owner = self.tasks.get(mutex["owner"]) if mutex else None
                if (owner and owner["state"] == "READY"
                        and owner["priority"] < medium["priority"] < waiter["priority"]):
                    self.finding("priority_inversion", waiter=waiter["id"], owner=owner["id"],
                                 interferer=self.current, mutex=waiter["wait"], start=start,
                                 ticks=duration)
        if self.threshold is not None:
            for task, (since, exact) in self.ready.items():
                wait = self.elapsed - since
                if task not in self.delayed and wait > self.threshold:
                    self.finding("ready_delay", task=task, observed_ticks=wait,
                                 lower_bound=not exact, threshold=self.threshold)
                    self.delayed.add(task)
        for (task, job), release in self.pending.items():
            elapsed = self.elapsed - release["start"]
            if elapsed > release["deadline"] and not release["miss"]:
                self.finding("deadline_miss", task=task, job=job, elapsed=elapsed,
                             deadline=release["deadline"], release_tick=release["tick"])
                release["miss"] = True

    def make_ready(self, task):
        row = self.tasks[task]
        row.update(state="READY", wait=0, wait_kind=0, timeout=0)
        self.ready.setdefault(task, (self.elapsed, True))

    def switch(self, incoming, outgoing):
        if (outgoing != self.current or
                (incoming and self.tasks.get(incoming, {}).get("state") not in ("READY", "RUNNING"))):
            self.gap("SWITCH disagrees with known tasks or outgoing context")
            return
        if outgoing and outgoing != incoming and self.tasks[outgoing]["state"] == "RUNNING":
            self.make_ready(outgoing)
        # This opt-in model assumes a single CPU, no affinity and no scheduler lock.
        if self.policy and not self.depth and not self.isrs:
            priority = self.tasks[incoming]["priority"] if incoming else -1
            higher = sorted(t for t, row in self.tasks.items()
                            if row["state"] == "READY" and row["priority"] > priority)
            if higher:
                self.finding("scheduler_choice", selected=incoming, higher_ready=higher,
                             policy=self.policy)
        if incoming:
            ready = self.ready.pop(incoming, None)
            if ready:
                self.ready_latencies.append(dict(task=incoming, tick=self.tick,
                                                 ticks=self.elapsed - ready[0], lower_bound=not ready[1]))
            self.delayed.discard(incoming)
            self.tasks[incoming].update(state="RUNNING", wait=0, wait_kind=0, timeout=0)
        self.current = incoming

    def job_event(self, kind, task, job, deadline):
        key = (task, job)
        if kind == "JOB_RELEASE":
            if key in self.pending:
                self.gap("job ID reused before completion")
                return
            self.pending[key] = dict(start=self.elapsed, tick=self.tick, deadline=deadline, miss=False)
            if task in self.last_release and task in self.periods:
                interval = self.elapsed - self.last_release[task]
                self.jitter.append(dict(task=task, job=job, tick=self.tick, interval=interval,
                                        jitter=interval - self.periods[task]))
            self.last_release[task] = self.elapsed
        else:
            release = self.pending.pop(key, None)
            # A job can have started before this epoch's initial snapshot.
            if release:
                self.job_times.append(dict(task=task, job=job, tick=self.tick,
                                           ticks=self.elapsed - release["start"],
                                           deadline=release["deadline"]))

    def apply(self, kind, task, a, b):
        if kind == "SWITCH":
            self.switch(task, a)
        elif kind == "ISR_ENTER":
            self.isrs.append(task)
            self.isr_entries[task] += 1
        elif kind == "ISR_EXIT":
            if not self.isrs or self.isrs.pop() != task:
                self.gap("unmatched ISR_EXIT")
        elif kind == "CRITICAL_ENTER":
            if self.depth == 0:
                self.critical_since = self.elapsed
            self.depth += 1
        elif kind == "CRITICAL_EXIT":
            if not self.depth:
                self.gap("unmatched CRITICAL_EXIT")
                return
            self.depth -= 1
            if self.depth == 0 and self.critical_since is not None:
                self.critical_max = max(self.critical_max, self.elapsed - self.critical_since)
                self.critical_since = None
        elif kind == "TASK_CREATE":
            if task <= self.last_task_id:
                self.gap("TASK_CREATE requires a new increasing ID")
                return
            self.last_task_id = task
            self.tasks[task] = dict(id=task, priority=a, base_priority=a)
            self.make_ready(task)
        elif kind == "RESOURCE_CREATE":
            if task <= self.last_resource_id:
                self.gap("RESOURCE_CREATE requires a new increasing ID")
            else:
                self.last_resource_id = task
                self.resources[task] = dict(id=task, owner=0)
        elif kind == "RESOURCE_DELETE":
            if (self.resources.get(task, {}).get("owner") != 0
                    or any(row.get("wait_kind") == 8 and row["wait"] == task
                           for row in self.tasks.values())):
                self.gap("RESOURCE_DELETE requires an existing unused resource")
            else:
                del self.resources[task]
        elif task not in self.tasks:
            self.gap(f"{kind} has no matching task")
        elif kind == "TASK_DELETE":
            if task == self.current or any(row["owner"] == task for row in self.resources.values()):
                self.gap("TASK_DELETE on a current task or mutex owner")
                return
            self.tasks.pop(task)
            self.ready.pop(task, None)
            self.delayed.discard(task)
            self.last_release.pop(task, None)
            self.pending = {key: value for key, value in self.pending.items() if key[0] != task}
        elif kind in ("WAKE", "READY"):
            self.make_ready(task)
        elif kind in ("BLOCK", "MUTEX_WAIT"):
            if kind == "MUTEX_WAIT" and a not in self.resources:
                self.gap("MUTEX_WAIT has no matching resource")
                return
            self.ready.pop(task, None)
            self.delayed.discard(task)
            self.tasks[task].update(state="BLOCKED", wait=a, timeout=b,
                                    wait_kind=8 if kind == "MUTEX_WAIT" else 5)
        elif kind == "PRIORITY_CHANGE":
            self.tasks[task]["priority"] = a
        elif kind == "MUTEX_LOCK":
            if self.resources.get(a, {}).get("owner") != 0:
                self.gap("MUTEX_LOCK requires an existing unowned mutex")
                return
            self.resources[a]["owner"] = task
            waiter = self.tasks[task]
            if waiter["wait_kind"] == 8 and waiter["wait"] == a:
                self.make_ready(task)
                if task == self.current:
                    waiter["state"] = "RUNNING"
                    self.ready.pop(task)
        elif kind == "MUTEX_UNLOCK":
            if self.resources.get(a, {}).get("owner") != task:
                self.gap("mutex unlock by unknown owner")
            else:
                self.resources[a]["owner"] = 0
        elif kind in ("JOB_RELEASE", "JOB_COMPLETE"):
            self.job_event(kind, task, a, b)
        else:
            self.gap(f"unsupported event {kind}")

    def consume(self, event):
        seq = word(event["seq"], "seq")
        tick = word(event["tick"], "tick")
        kind = event["kind"]
        start, previous_seq = self.tick, self.seq
        self.tick, self.seq = tick, seq
        if event.get("cpu", 0) != 0:
            raise ValueError("RTOS ABI v1 supports CPU 0")
        if previous_seq is not None and (seq - previous_seq) & MASK != 1:
            self.gap("sequence discontinuity")
        if kind == "TRACE_LOSS":
            self.gap("explicit TRACE_LOSS")
            return
        if self.known:
            delta = (tick - start) & MASK
            if delta >= HALF_RANGE:
                self.gap("ambiguous timestamp distance")
            else:
                self.elapsed += delta
                self.interval(start, delta)
        if kind == "SNAPSHOT":
            if event.get("snapshot") is not None:
                if event["snapshot"]["tick"] != tick:
                    raise ValueError("checkpoint tick does not match marker")
                self.baseline(event["snapshot"])
            return
        if self.known:
            self.apply(kind, word(event["object_id"], "object_id"),
                       word(event["arg0"], "arg0"), word(event["arg1"], "arg1"))
            if self.known:
                self.check_cycles()

    def observe_halt(self, snapshot):
        halt_tick = word(snapshot["tick"], "snapshot.tick")
        previous = self.tick
        # A HALT observation is independent of the last recorded event. When
        # recording is off, the port keeps updating the live tables and tick.
        self.tick, self.seq = halt_tick, None
        if self.known and (previous != halt_tick or self.current != snapshot["current"]
                           or self.depth != snapshot.get("critical_depth", 0)
                           or self.isrs != snapshot.get("isr_stack", [])
                           or self.tasks != scheduler_tasks(snapshot)
                           or self.resources != rows_by_id(snapshot, "resources")):
            self.gap("HALT snapshot is outside the recorded history", since=previous)
        self.check_cycles(final=snapshot)

    def finish(self, snapshot):
        if snapshot is not None:
            self.observe_halt(snapshot)
        state = None
        if self.known:
            state = dict(tick=self.tick, current=self.current, tasks=list(self.tasks.values()),
                         resources=list(self.resources.values()), isr_stack=self.isrs,
                         critical_depth=self.depth)
        observed = sum(self.task_ticks.values()) + sum(self.isr_ticks.values())
        stats = dict(observed_ticks=observed, task_ticks=dict(self.task_ticks),
                     isr_ticks=dict(self.isr_ticks), isr_entries=dict(self.isr_entries),
                     cpu_load=(observed - self.task_ticks[0]) / observed if observed else None,
                     critical_ticks=self.critical_ticks, max_completed_critical_ticks=self.critical_max,
                     ready_latency=self.ready_latencies, job_response=self.job_times, release_jitter=self.jitter)
        return dict(stats=stats, diagnostics=self.diagnostics, timeline=self.timeline,
                    history_known=self.known, state=state, snapshot=snapshot)


def analyze(capture, at_seq=None):
    """Return checked history intervals and findings; a HALT snapshot describes only its own instant."""
    if not isinstance(capture, dict) or capture.get("version") != 1:
        raise ValueError("unsupported RTOS capture version")
    if not word(capture["clock_hz"], "clock_hz"):
        raise ValueError("clock_hz must be positive")
    replay = Replay(capture)
    lost = word(capture["lost"], "lost")
    if lost:
        replay.gap(f"{lost} lost event(s)")
    elif capture.get("baseline") is not None:
        replay.baseline(capture["baseline"])
    else:
        replay.gap("no baseline")
    for event in capture["events"]:
        replay.consume(event)
        if at_seq is not None and event["seq"] == at_seq:
            return replay.finish(None)
    if at_seq is not None:
        raise ValueError(f"sequence {at_seq} is not in this capture")
    return replay.finish(capture.get("snapshot"))


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("capture", help="RTOS v1 JSON capture from GDB, or - for stdin")
    parser.add_argument("--at-seq", type=int, help="reconstruct state immediately after this event")
    args = parser.parse_args(argv)
    try:
        document = sys.stdin.read() if args.capture == "-" else Path(args.capture).read_text(encoding="utf-8")
        result = analyze(json.loads(document), args.at_seq)
    except (OSError, ValueError, KeyError, TypeError) as error:
        parser.exit(1, f"luch-rtos: {error}\n")
    print(json.dumps(result, indent=2))


if __name__ == "__main__":
    main()
