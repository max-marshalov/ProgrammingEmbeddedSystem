import importlib.util
import json
from pathlib import Path
import subprocess
import sys
import unittest


MODULE = Path(__file__).resolve().parents[1] / "luch_rtos_analysis.py"
spec = importlib.util.spec_from_file_location("luch_rtos_analysis", MODULE)
analysis = importlib.util.module_from_spec(spec)
spec.loader.exec_module(analysis)


def task(ident, priority, state="READY", wait=0, timeout=0, wait_kind=0):
    return dict(id=ident, priority=priority, base_priority=priority, state=state,
                wait=wait, timeout=timeout, wait_kind=wait_kind)


def snapshot(tick=0, current=0, tasks=(), resources=()):
    return dict(tick=tick, current=current, tasks=list(tasks), resources=list(resources))


def capture(baseline, entries, **options):
    events = []
    for seq, (tick, kind, obj, a, b) in enumerate(entries):
        events.append(dict(seq=seq, tick=tick, kind=kind, object_id=obj, arg0=a, arg1=b, cpu=0))
    return dict(version=1, build_id=123, clock_hz=1000, baseline=baseline, events=events,
                lost=0, **options)


def codes(result):
    return [finding["kind"] for finding in result["diagnostics"]]


class AnalysisTest(unittest.TestCase):
    def test_periods_requires_an_object(self):
        with self.assertRaisesRegex(ValueError, "periods must be an object"):
            analysis.analyze(capture(snapshot(), [], periods=[]))

    def test_elapsed_ticks_wrap_irq_nesting_and_outermost_critical(self):
        # Recover elapsed time through one wrap, attribute each interval once.
        data = capture(snapshot(0xfffffffe, 1, [task(1, 5, "RUNNING")]), [
            (0xfffffffe, "CRITICAL_ENTER", 0, 0, 0),
            (1, "ISR_ENTER", 15, 0, 0),
            (3, "ISR_ENTER", 19, 0, 0),
            (4, "ISR_EXIT", 19, 0, 0),
            (6, "ISR_EXIT", 15, 0, 0),
            (7, "CRITICAL_ENTER", 0, 0, 0),
            (9, "CRITICAL_EXIT", 0, 0, 0),
            (10, "CRITICAL_EXIT", 0, 0, 0),
            (11, "SWITCH", 0, 1, 0),
            (15, "SWITCH", 1, 0, 0),
        ])
        for i, event in enumerate(data["events"]):
            event["seq"] = (0xfffffffe + i) & 0xffffffff
        result = analysis.analyze(data)
        self.assertEqual([], codes(result))
        stats = result["stats"]
        self.assertEqual({15: 4, 19: 1}, stats["isr_ticks"])
        self.assertEqual({1: 8, 0: 4}, stats["task_ticks"])
        self.assertEqual(17, stats["observed_ticks"])
        self.assertAlmostEqual(13/17, stats["cpu_load"])
        self.assertEqual(12, stats["critical_ticks"])
        self.assertEqual(12, stats["max_completed_critical_ticks"])

    def test_inversion_requires_measured_interference_and_effective_priority(self):
        data = capture(snapshot(0, 1, [task(1, 1, "RUNNING"), task(2, 4), task(3, 10)]), [
            (1, "RESOURCE_CREATE", 99, 0, 0),
            (2, "MUTEX_LOCK", 1, 99, 0),
            (3, "MUTEX_WAIT", 3, 99, 0),
            (4, "SWITCH", 2, 1, 0),
            (5, "ISR_ENTER", 15, 0, 0),
            (19, "ISR_EXIT", 15, 0, 0),
            (21, "PRIORITY_CHANGE", 1, 10, 0),
            (23, "SWITCH", 1, 2, 0),
            (27, "MUTEX_UNLOCK", 1, 99, 0),
            (28, "WAKE", 3, 0, 0),
            (30, "RESOURCE_DELETE", 99, 0, 0),
        ])
        result = analysis.analyze(data)
        evidence = result["diagnostics"]
        self.assertEqual(["priority_inversion", "priority_inversion"], codes(result))
        self.assertEqual(3, sum(row["ticks"] for row in evidence))
        self.assertTrue(all((row["owner"], row["waiter"], row["interferer"], row["mutex"]) ==
                            (1, 3, 2, 99) for row in evidence))
        self.assertEqual([], result["state"]["resources"])

    def test_deadlock_wait_cycle_and_unknown_block(self):
        tasks = [task(1, 3, "BLOCKED", 100, wait_kind=8), task(2, 9, "BLOCKED", 200, wait_kind=8)]
        for timeout, kind, expected in ((0, 8, ["deadlock"]), (6, 8, ["wait_cycle"]), (0, 5, [])):
            with self.subTest(timeout=timeout, kind=kind):
                tasks[1].update(timeout=timeout, wait_kind=kind)
                state = snapshot(tasks=tasks, resources=[dict(id=100, owner=2), dict(id=200, owner=1)])
                result = analysis.analyze(capture(state, [], snapshot=state))
                self.assertEqual(expected, codes(result))

    def test_censored_ready_and_interleaved_jobs(self):
        data = capture(snapshot(10, tasks=[task(1, 8), task(2, 3)]), [
            (13, "SWITCH", 1, 0, 0),
            (14, "JOB_RELEASE", 1, 100, 4),
            (15, "JOB_RELEASE", 1, 101, 2),
            (17, "JOB_COMPLETE", 1, 101, 0),
            (20, "JOB_COMPLETE", 1, 100, 0),
            (21, "SWITCH", 2, 1, 0),
            (25, "SWITCH", 1, 2, 0),
        ], ready_threshold=4, periods={"1": 2})
        result = analysis.analyze(data)
        misses = [f for f in result["diagnostics"] if f["kind"] == "deadline_miss"]
        self.assertEqual([(100, 6)], [(x["job"], x["elapsed"]) for x in misses])
        self.assertEqual([2, 6], [row["ticks"] for row in result["stats"]["job_response"]])
        self.assertEqual(-1, result["stats"]["release_jitter"][0]["jitter"])
        self.assertEqual([(3, True), (11, True), (4, False)],
                         [(row["ticks"], row["lower_bound"]) for row in result["stats"]["ready_latency"]])
        delay = next(f for f in result["diagnostics"] if f["kind"] == "ready_delay")
        self.assertTrue(delay["lower_bound"])
        self.assertEqual(2, delay["task"])

    def test_gap_cancels_pending_jobs_and_waits_until_anchored_snapshot(self):
        data = capture(snapshot(0, 1, [task(1, 1, "RUNNING")]), [
            (0, "JOB_RELEASE", 1, 1, 2),
            (50, "JOB_COMPLETE", 1, 1, 0),  # omitted sequence number
            (80, "SNAPSHOT", 0, 0, 0),  # unanchored marker cannot restore state
            (100, "SNAPSHOT", 0, 0, 0),
            (102, "SWITCH", 1, 0, 0),
        ])
        for event in data["events"][1:]:
            event["seq"] += 1
        data["events"][3]["snapshot"] = snapshot(100, tasks=[task(1, 1)])
        self.assertIsNone(analysis.analyze(data, at_seq=3)["state"])
        result = analysis.analyze(data)
        self.assertEqual(["trace_gap"], codes(result))
        self.assertTrue(result["history_known"])
        self.assertEqual({0: 2}, result["stats"]["task_ticks"])
        self.assertEqual([], result["stats"]["job_response"])

    def test_terminal_snapshot_after_overwrite_is_only_evidence_of_current_state(self):
        state = snapshot(50, tasks=[task(1, 1, "BLOCKED", 8, wait_kind=8)],
                         resources=[dict(id=8, owner=1)])
        data = capture(snapshot(), [(43, "SWITCH", 1, 0, 0)], snapshot=state)
        data["lost"] = 2
        result = analysis.analyze(data)
        self.assertFalse(result["history_known"])
        self.assertEqual(0, result["stats"]["observed_ticks"])
        self.assertEqual(["trace_gap", "deadlock"], codes(result))
        self.assertEqual("halt", result["diagnostics"][1]["source"])

    def test_ambiguous_clock_and_explicit_loss_do_not_produce_metric(self):
        for tick, kind in ((0x80000000, "SWITCH"), (50, "TRACE_LOSS")):
            data = capture(snapshot(), [(tick, kind, 0, 0, 0)])
            result = analysis.analyze(data)
            self.assertEqual(["trace_gap"], codes(result))
            self.assertIsNone(result["stats"]["cpu_load"])

    def test_mutex_handoff_readies_matching_waiter_and_keeps_context_snapshot_only(self):
        worker = task(1, 3, "BLOCKED", 100, wait_kind=8)
        worker["saved_sp"] = 0x20000020
        initial = snapshot(0, tasks=[worker], resources=[dict(id=100, owner=0)])
        halted = snapshot(6, 1, [dict(task(1, 3, "RUNNING"), saved_sp=0x20000020)],
                          resources=[dict(id=100, owner=1)])
        data = capture(initial, [(1, "MUTEX_LOCK", 1, 100, 0), (6, "SWITCH", 1, 0, 0)],
                       snapshot=halted)
        self.assertEqual("READY", analysis.analyze(data, at_seq=0)["state"]["tasks"][0]["state"])
        result = analysis.analyze(data)
        self.assertEqual(5, result["stats"]["ready_latency"][0]["ticks"])
        self.assertNotIn("saved_sp", result["state"]["tasks"][0])
        self.assertEqual(0x20000020, result["snapshot"]["tasks"][0]["saved_sp"])

    def test_impossible_transition_invalidates_history(self):
        initial = snapshot(tasks=[task(1, 3, "BLOCKED", 100, wait_kind=8)],
                           resources=[dict(id=100, owner=1)])
        for kind, obj, arg in [("MUTEX_LOCK", 1, 100), ("SWITCH", 1, 0),
                               ("RESOURCE_DELETE", 100, 0), ("TASK_DELETE", 1, 0)]:
            with self.subTest(kind=kind):
                result = analysis.analyze(capture(initial, [(0, kind, obj, arg, 0)]))
                self.assertFalse(result["history_known"])
                self.assertEqual("trace_gap", codes(result)[-1])
        reuse = capture(snapshot(), [(0, "TASK_CREATE", 3, 5, 0), (1, "TASK_DELETE", 3, 0, 0),
                                     (2, "TASK_CREATE", 3, 5, 0)])
        self.assertFalse(analysis.analyze(reuse)["history_known"])

    def test_generic_block_and_mutex_ids_are_separate(self):
        state = snapshot(tasks=[task(1, 3, "BLOCKED", 7, wait_kind=5)],
                         resources=[dict(id=7, owner=0)])
        result = analysis.analyze(capture(state, [(0, "RESOURCE_DELETE", 7, 0, 0)]))
        self.assertEqual([], result["diagnostics"])
        self.assertEqual([], result["state"]["resources"])
        self.assertEqual(7, result["state"]["tasks"][0]["wait"])

    def test_halt_cycle_has_its_own_tick_and_no_trace_sequence(self):
        initial = snapshot(tasks=[task(1, 3)], resources=[dict(id=7, owner=1)])
        for halt_tick in (5, 9):
            with self.subTest(halt_tick=halt_tick):
                final = snapshot(halt_tick, tasks=[task(1, 3, "BLOCKED", 7, wait_kind=8)],
                                 resources=[dict(id=7, owner=1)])
                data = capture(initial, [(5, "PRIORITY_CHANGE", 1, 3, 0)], snapshot=final)
                result = analysis.analyze(data)
                self.assertEqual(["trace_gap", "deadlock"], codes(result))
                cycle = result["diagnostics"][-1]
                self.assertEqual(("halt", halt_tick, None), (cycle["source"], cycle["tick"], cycle["seq"]))
                self.assertEqual(5, result["stats"]["observed_ticks"])
                self.assertIsNone(result["state"])
                self.assertEqual(1, len(analysis.analyze(data, at_seq=0)["state"]["tasks"]))
        data = capture(final, [], snapshot=snapshot(10, tasks=[task(1, 3)]))
        result = analysis.analyze(data)
        self.assertEqual(["deadlock", "trace_gap"], codes(result))
        self.assertFalse(result["history_known"])
        self.assertEqual(0, result["stats"]["observed_ticks"])

    def test_policy_is_explicit_historical_state_offline(self):
        data = capture(snapshot(tasks=[task(1, 9), task(2, 2)]), [(2, "SWITCH", 2, 0, 0)],
                       snapshot=snapshot(3))
        self.assertNotIn("scheduler_choice", codes(analysis.analyze(data)))
        data["scheduler_policy"] = "fixed-priority-preemptive"
        run = subprocess.run([sys.executable, MODULE, "-", "--at-seq", "0"], input=json.dumps(data),
                             capture_output=True, text=True, check=True)
        result = json.loads(run.stdout)
        self.assertEqual(["scheduler_choice"], codes(result))
        self.assertEqual(2, result["state"]["current"])
        self.assertIsNone(result["snapshot"])


if __name__ == "__main__":
    unittest.main()
