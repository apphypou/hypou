import importlib.util
from pathlib import Path
import unittest
spec = importlib.util.spec_from_file_location("check",Path(__file__).resolve().parents[1] / "Scripts/check.py")
gate = importlib.util.module_from_spec(spec)
spec.loader.exec_module(gate)

class RunnerProof(unittest.TestCase):
    def test_empty(self): self.assertEqual(gate.evaluate(0,""),"NO_EXECUTED_TESTS")
    def test_empty_framework(self): self.assertEqual(gate.evaluate(0,"Test run with 0 tests passed"),"NO_EXECUTED_TESTS")
    def test_skipped(self): self.assertEqual(gate.counts("Executed 2 tests, with 2 tests skipped and 0 failures"), 0)
    def test_skipped_modern(self): self.assertEqual(gate.counts("Test x skipped\nTest run with 1 test passed"), 0)
    def test_exit_status_first(self): self.assertEqual(gate.evaluate(1,"Executed 2 tests, with 0 failures"), "FAILED")
    def test_duplicate_summaries(self): self.assertEqual(gate.counts(("Executed 3 tests, with 0 failures\n"*3)+"Test run with 0 tests passed"),3)
    def test_modern_only(self): self.assertEqual(gate.counts("Test run with 4 tests in 1 suite passed"),4)
    def test_cardinality(self): self.assertEqual(len(set(gate.PACKAGES)),5)
