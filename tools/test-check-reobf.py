"""Tests for check-reobf.py's forwarding-default rule, on class files that javac compiles from the fixtures below."""

import importlib.util
import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path

spec = importlib.util.spec_from_file_location("check_reobf", Path(__file__).with_name("check-reobf.py"))
check_reobf = importlib.util.module_from_spec(spec)
spec.loader.exec_module(check_reobf)

# Base stands in for BlockEntity and Sub for an endpoint machine; each interface declares pos() as a default.
FIXTURES = {
    "Base": "public class Base { public Object pos() { return null; } }",
    "Sub": "public class Sub extends Base {}",
    "Other": "public class Other extends Base {}",
    "Viewer": "public interface Viewer { Object pos(); }",
    "CastsToBase": "public interface CastsToBase { default Object pos() { return ((Base) this).pos(); } }",
    "CastsToSub": "public interface CastsToSub { default Object pos() { return ((Sub) this).pos(); } }",
    "CastsToOther": "public interface CastsToOther { default Object pos() { return ((Other) this).pos(); } }",
    "CallsOtherMethod": "public interface CallsOtherMethod { default Object pos() { return ((Base) this).hashCode(); } }",
    "CallsInterface": "public interface CallsInterface { default Object pos() { return ((Viewer) this).pos(); } }",
    "Abstract": "public interface Abstract { Object pos(); }",
}
DESCRIPTOR = "()Ljava/lang/Object;"
SUB_CHAIN = ["Sub", "Base", "java/lang/Object"]


class ForwardingDefaultTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        javac = shutil.which("javac")
        if javac is None:
            raise unittest.SkipTest("javac is not on PATH")
        cls.directory = tempfile.TemporaryDirectory()
        root = Path(cls.directory.name)
        for name, source in FIXTURES.items():
            (root / f"{name}.java").write_text(source + "\n", encoding="utf-8")
        subprocess.run([javac, "--release", "17", "-d", str(root / "out"), *sorted(str(p) for p in root.glob("*.java"))],
                       check=True)
        cls.classes = {name: (root / "out" / f"{name}.class").read_bytes() for name in FIXTURES}

    @classmethod
    def tearDownClass(cls):
        cls.directory.cleanup()

    def accepts(self, interface, inherited_name="pos", chain=SUB_CHAIN):
        return check_reobf.accepts_forwarding(self.classes[interface], "pos", DESCRIPTOR, inherited_name, chain)

    def test_reads_the_cast_and_the_call(self):
        self.assertEqual(check_reobf.forwarding_target(self.classes["CastsToBase"], "pos", DESCRIPTOR),
                         ("pos", DESCRIPTOR, "Base", "Base"))

    def test_accepts_a_cast_to_a_superclass_or_the_class_itself(self):
        self.assertTrue(self.accepts("CastsToBase"))
        self.assertTrue(self.accepts("CastsToSub"))

    def test_rejects_a_cast_outside_the_implementing_class_chain(self):
        # Other extends Base, so the call names an inherited method, but casting a Sub to Other throws.
        self.assertFalse(self.accepts("CastsToOther"))
        self.assertFalse(self.accepts("CastsToSub", chain=["Other", "Base", "java/lang/Object"]))

    def test_rejects_another_method_name_or_a_renamed_target(self):
        self.assertFalse(self.accepts("CallsOtherMethod"))
        self.assertFalse(self.accepts("CastsToBase", inherited_name="m_58899_"))

    def test_rejects_an_interface_call_and_an_abstract_method(self):
        self.assertFalse(self.accepts("CallsInterface"))
        self.assertFalse(self.accepts("Abstract"))


if __name__ == "__main__":
    unittest.main()
