import pathlib
import tempfile
import unittest
import os
import check

class GateTests(unittest.TestCase):
    def one(self, source, cutoff=0):
        with tempfile.TemporaryDirectory() as d:
            p=pathlib.Path(d)/"TEST-x.xml";p.write_text(source);os.utime(p,ns=(1000000000,1000000000))
            return check.observe([p],cutoff)["status"]
    def test_empty(self):self.assertEqual(check.observe([],0)["status"],"NO_EXECUTED_TESTS")
    def test_duplicate(self):self.assertEqual(self.one('<testsuite>'+('<testcase name="a" classname="B"/>'*2)+'</testsuite>'),"INVALID_CASE")
    def test_skipped(self):self.assertEqual(self.one('<testsuite><testcase name="x" classname="B"><skipped/></testcase></testsuite>'),"NO_EXECUTED_TESTS")
    def test_fail(self):self.assertEqual(self.one('<testsuite><testcase name="x" classname="B"><failure/></testcase></testsuite>'),"FAILED")
    def test_fresh(self):self.assertEqual(self.one('<testsuite><testcase name="x" classname="B"/></testsuite>'),"PASSED")
    def test_stale(self):self.assertEqual(self.one('<testsuite><testcase name="x" classname="B"/></testsuite>',1000000001),"NO_EXECUTED_TESTS")
    def test_malformed(self):self.assertEqual(self.one('<broken>'),"INVALID_XML")
    def test_missing_identity(self):self.assertEqual(self.one('<testsuite><testcase name="x"/></testsuite>'),"INVALID_CASE")
    def test_cardinality(self):self.assertEqual(len(set(check.MODS)),5)
