import tempfile
import unittest
from pathlib import Path
from xml.etree import ElementTree as ET

from check_gametest import EXPECTED, verify


class GameTestReportTest(unittest.TestCase):
    def check_report(self, names, status=None):
        root = ET.Element('testsuite')
        suite = ET.SubElement(root, 'testsuite')
        for i, name in enumerate(names):
            case = ET.SubElement(suite, 'testcase', name=name)
            if status and i == 0:
                ET.SubElement(case, status)
        with tempfile.TemporaryDirectory() as temp:
            report = Path(temp) / 'report.xml'
            ET.ElementTree(root).write(report)
            return verify(report)

    def test_requires_every_case(self):
        self.assertEqual(self.check_report(EXPECTED), sorted(EXPECTED))
        with self.assertRaisesRegex(ValueError, 'missing GameTest'):
            self.check_report(())

    def test_rejects_failure_error_skip_and_duplicate(self):
        for status in ('failure', 'error', 'skipped'):
            with self.subTest(status=status), self.assertRaisesRegex(ValueError, 'did not pass'):
                self.check_report(EXPECTED, status)
        with self.assertRaisesRegex(ValueError, 'duplicate GameTest'):
            self.check_report([*EXPECTED, min(EXPECTED)])
