"""Check the UART verifier without a connected board."""
from contextlib import redirect_stdout
from io import StringIO
from unittest import TestCase
from unittest.mock import Mock

import verify


class TerminalTest(TestCase):
    def run_script(self, donation):
        port = Mock()
        replies = [
            "TOTAL 12/12 PASS", "OK",
            "OK", "OK", donation,
        ]
        port.read_until.side_effect = [(s + "\r\n> ").encode() for s in replies]
        with redirect_stdout(StringIO()):
            verify.verify(port)

    def test_bad_status_cannot_pass_even_with_donation(self):
        with self.assertRaisesRegex(ValueError, "H: INVALID"):
            self.run_script("INVALID\r\ntask=4 prio=5 WAIT_LOCK\r\nLOW base=16 effective=5")

    def test_missing_wait(self):
        with self.assertRaisesRegex(ValueError, "no priority donation"):
            self.run_script("OK\r\nLOW base=16 effective=5")

    def test_missing_effective_priority(self):
        with self.assertRaisesRegex(ValueError, "Missing effective"):
            self.run_script("OK\r\ntask=4 prio=5 WAIT_LOCK")
