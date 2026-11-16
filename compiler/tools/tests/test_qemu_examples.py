import importlib.util
import sys
import unittest
from pathlib import Path
from unittest.mock import patch

sys.dont_write_bytecode = True
path = Path(__file__).resolve().parents[1] / "qemu_examples.py"
spec = importlib.util.spec_from_file_location("qemu_examples", path)
examples = importlib.util.module_from_spec(spec)
spec.loader.exec_module(examples)


class TerminalStateTest(unittest.TestCase):
    def test_program_error_state_is_not_treated_as_final_before_hardfault(self):
        with patch.object(examples.probe, "read_word", side_effect=[3, 4]) as read, \
             patch.object(examples.time, "monotonic", return_value=0), \
             patch.object(examples.time, "sleep"):
            self.assertEqual(4, examples.wait_for_terminal(None, None, 42, 1))
            self.assertEqual(2, read.call_count)

    def test_normal_return_stops_immediately(self):
        with patch.object(examples.probe, "read_word", return_value=2) as read, \
             patch.object(examples.time, "monotonic", return_value=0):
            self.assertEqual(2, examples.wait_for_terminal(None, None, 42, 1))
            self.assertEqual(1, read.call_count)


if __name__ == "__main__":
    unittest.main()
