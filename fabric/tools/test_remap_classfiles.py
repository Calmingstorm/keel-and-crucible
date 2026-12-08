"""Focused parser tests using in-memory classfiles; no JVM needed."""

import struct
import sys
import tempfile
import unittest
from pathlib import Path
from zipfile import ZipFile

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "tools"))
try:
    from remap_classfiles import (
        ACC_ABSTRACT,
        ACC_INTERFACE,
        ACC_PUBLIC,
        ACC_STATIC,
        ClassFormatError,
        ClassPath,
        INVOKEINTERFACE,
        INVOKESPECIAL,
        INVOKEVIRTUAL,
        MethodRef,
        TinyMappings,
        parse_class,
        straight_line_forwarder,
    )
finally:
    sys.path.pop(0)


def u2(*values):
    return struct.pack(f">{len(values)}H", *values)


def u4(value):
    return struct.pack(">I", value)


class ClassBytes:
    def __init__(self):
        self.pool = []

    def constant(self, tag, payload, slots=1):
        self.pool.append(bytes([tag]) + payload)
        index = len(self.pool)
        if slots == 2:
            self.pool.append(b"")
        return index

    def utf8(self, text):
        raw = text.encode() if isinstance(text, str) else text
        return self.constant(1, u2(len(raw)) + raw)

    def klass(self, name):
        return self.constant(7, u2(self.utf8(name)))

    def method_ref(self, owner, name, descriptor, tag=10):
        nat = self.constant(12, u2(self.utf8(name), self.utf8(descriptor)))
        return self.constant(tag, u2(self.klass(owner), nat))

    def attribute(self, name, body):
        return u2(self.utf8(name)) + u4(len(body)) + body

    def method(self, name, descriptor, flags=ACC_PUBLIC, code=None, handlers=0):
        attrs = []
        if code is not None:
            body = (u2(16, 16) + u4(len(code)) + code + u2(handlers)
                    + u2(0, 1, 0, 0) * handlers + u2(1) + self.attribute("LineNumberTable", u2(0)))
            attrs.append(self.attribute("Code", body))
        return u2(flags, self.utf8(name), self.utf8(descriptor), len(attrs)) + b"".join(attrs)

    def finish(self, name="fixture/Default", superclass="java/lang/Object", interfaces=(),
               flags=ACC_PUBLIC, methods=(), fields=(), attributes=()):
        hierarchy = u2(flags, self.klass(name), self.klass(superclass) if superclass else 0, len(interfaces))
        hierarchy += u2(*(self.klass(itf) for itf in interfaces))
        return (b"\xca\xfe\xba\xbe" + u2(0, 65, len(self.pool) + 1) + b"".join(self.pool)
                + hierarchy + u2(len(fields)) + b"".join(fields) + u2(len(methods)) + b"".join(methods)
                + u2(len(attributes)) + b"".join(attributes))


def forwarder(descriptor, bytecode, *, opcode=INVOKEVIRTUAL, tag=10, invoked_descriptor=None,
              method_flags=ACC_PUBLIC, handlers=0):
    klass = ClassBytes()
    ref = klass.method_ref("fixture/Target", "run", invoked_descriptor or descriptor, tag)
    cast = klass.klass("fixture/Target")
    invoke = bytes([opcode]) + u2(ref)
    method = klass.method("proxy", descriptor, method_flags, bytecode(invoke, cast), handlers)
    parsed = parse_class(klass.finish(flags=ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT, methods=[method]))
    return straight_line_forwarder(parsed, parsed.methods[0])


class ClassParserTest(unittest.TestCase):
    def test_hierarchy_order_flags_method_ref_and_modified_utf8(self):
        # Long/double reserve two constant-pool indexes. Supplementary U+10400
        # and NUL use the classfile-specific UTF-8 encodings.
        klass = ClassBytes()
        klass.constant(5, b"\0" * 8, slots=2)
        klass.constant(6, b"\0" * 8, slots=2)
        ref = klass.method_ref("fixture/Direct", "run", "()V", 11)
        short_code = b"\x2a\xb9" + u2(ref) + b"\x01\x00\xb1"
        methods = [klass.method(b"z\xed\xa0\x81\xed\xb0\x80\xc0\x80", "()V", code=short_code),
                   klass.method("a", "(J)I", ACC_PUBLIC | ACC_ABSTRACT)]
        field = u2(ACC_STATIC, klass.utf8("count"), klass.utf8("I"), 1) + klass.attribute("Synthetic", b"")
        data = klass.finish(superclass="fixture/Super", interfaces=("fixture/Direct", "fixture/Marker"),
                            flags=ACC_PUBLIC | ACC_ABSTRACT, methods=methods, fields=[field],
                            attributes=[klass.attribute("SourceFile", u2(klass.utf8("Default.java")))])
        parsed = parse_class(data, "here!/fixture/Default.class")
        self.assertEqual(parsed.name, "fixture/Default")
        self.assertEqual(parsed.super_name, "fixture/Super")
        self.assertEqual(parsed.interfaces, ("fixture/Direct", "fixture/Marker"))
        self.assertEqual(parsed.access_flags, ACC_PUBLIC | ACC_ABSTRACT)
        self.assertEqual(parsed.origin, "here!/fixture/Default.class")
        self.assertEqual([(m.name, m.descriptor, m.access_flags, m.code) for m in parsed.methods],
                         [("z\U00010400\0", "()V", ACC_PUBLIC, short_code),
                          ("a", "(J)I", ACC_PUBLIC | ACC_ABSTRACT, None)])
        self.assertEqual(parsed.method_ref(ref), MethodRef("fixture/Direct", "run", "()V", True))
        with self.assertRaisesRegex(ClassFormatError, "index 2"):
            parsed.class_name(2)

    def test_malformed_files_report_the_origin(self):
        data = ClassBytes().finish(name="java/lang/Object", superclass=None)
        self.assertIsNone(parse_class(data).super_name)
        cases = ((b"\0" * 4 + data[4:], "bad magic"), (data[:-1], "truncated"),
                 (data + b"x", "trailing bytes"), (data[:10] + b"\x7f" + data[11:], "constant pool tag"))
        for broken, reason in cases:
            with self.subTest(reason=reason), self.assertRaisesRegex(ClassFormatError, f"bad.jar.*{reason}"):
                parse_class(broken, "bad.jar!/Object.class")

    def test_straight_line_forwarders(self):
        cast_call = forwarder("(J[IDFZ)J", lambda invoke, cast: (
            b"\x2a\xc0" + u2(cast) + b"\x1f\x2d\x18\x04\x17\x06\x15\x07" + invoke + b"\xad"))
        self.assertEqual(cast_call.opcode, INVOKEVIRTUAL)
        self.assertEqual(cast_call.receiver_cast, "fixture/Target")
        self.assertEqual(cast_call.reference, MethodRef("fixture/Target", "run", "(J[IDFZ)J", False))
        interface_call = forwarder("(JLjava/lang/Object;)Ljava/lang/Object;", lambda invoke, _: (
            b"\x19\x00\x1f\x2d" + invoke + b"\x04\x00\xb0"), opcode=INVOKEINTERFACE, tag=11)
        self.assertEqual(interface_call.opcode, INVOKEINTERFACE)
        self.assertIsNone(interface_call.receiver_cast)
        self.assertTrue(interface_call.reference.is_interface)
        for tag in (10, 11):
            with self.subTest(tag=tag):
                special_call = forwarder("()V", lambda invoke, _: b"\x2a" + invoke + b"\xb1",
                                         opcode=INVOKESPECIAL, tag=tag)
                self.assertEqual(special_call.opcode, INVOKESPECIAL)
                self.assertEqual(special_call.reference.is_interface, tag == 11)

    def test_non_forwarders_reject_changed_args_bad_invokes_and_side_effects(self):
        cases = (
            ("wrong receiver", b"\x01", b"\xac", {}),
            ("wrong local", b"\x2a\x1c", b"\xac", {}),
            ("wrong load type", b"\x2a\x23", b"\xac", {}),
            ("constant argument", b"\x2a\x03", b"\xac", {}),
            ("wrong return", b"\x2a\x1b", b"\xb0", {}),
            ("extra instruction", b"\x2a\x1b", b"\xac\x00", {}),
            ("branch", b"\x2a\x1b\xa7\x00\x03", b"\xac", {}),
            ("handler", b"\x2a\x1b", b"\xac", {"handlers": 1}),
            ("static method", b"\x2a\x1b", b"\xac", {"method_flags": ACC_PUBLIC | ACC_STATIC}),
            ("static invoke", b"\x2a\x1b", b"\xac", {"opcode": 0xB8}),
            ("argument type changed", b"\x2a\x1b", b"\xac", {"invoked_descriptor": "(Z)I"}),
            ("non-method ref", b"\x2a\x1b", b"\xac", {"tag": 9}),
            ("virtual/interface mismatch", b"\x2a\x1b", b"\xac", {"tag": 11}),
            ("interface/virtual mismatch", b"\x2a\x1b", b"\x02\x00\xac", {"opcode": INVOKEINTERFACE}),
            ("wrong interface slot count", b"\x2a\x1b", b"\x01\x00\xac", {"opcode": INVOKEINTERFACE, "tag": 11}),
            ("nonzero interface pad", b"\x2a\x1b", b"\x02\x01\xac", {"opcode": INVOKEINTERFACE, "tag": 11}),
        )
        for label, head, tail, kwargs in cases:
            with self.subTest(case=label):
                self.assertIsNone(forwarder("(I)I", lambda invoke, _: head + invoke + tail, **kwargs))
        self.assertIsNone(forwarder("()V", lambda invoke, _: b"\x2a" + invoke + invoke + b"\xb1"))
        self.assertIsNone(forwarder("()V", lambda invoke, _: b"\x2a\xc0\x00"))


class ClassPathTest(unittest.TestCase):
    def test_order_origins_and_lazy_loading(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            directory = root / "dir"
            file = directory / "fixture/Default.class"
            file.parent.mkdir(parents=True)
            data = ClassBytes().finish()
            file.write_bytes(data)
            archive = root / "classes.jar"
            with ZipFile(archive, "w") as jar:
                jar.writestr("fixture/Default.class", b"not selected")
                jar.writestr("fixture/Broken.class", b"not a class")
                jar.writestr("fixture/Other.class", ClassBytes().finish(name="fixture/Other"))
                jar.writestr("fixture/Mismatch.class", data)
                jar.writestr("META-INF/Other.class", b"ignored")
                jar.writestr("module-info.class", b"ignored")
            with ClassPath([directory, archive]) as cp:
                self.assertEqual(list(cp.names()), ["fixture/Default", "fixture/Broken", "fixture/Other", "fixture/Mismatch"])
                self.assertIsNone(cp.get("fixture/Missing"))
                selected = cp.get("fixture/Default")
                self.assertIs(selected, cp.get("fixture/Default"))
                self.assertEqual(selected.origin, str(file))
                self.assertEqual(cp.get("fixture/Other").origin, f"{archive}!/fixture/Other.class")
                with self.assertRaisesRegex(ClassFormatError, "classes.jar!/fixture/Broken.class"):
                    cp.get("fixture/Broken")
                with self.assertRaisesRegex(ClassFormatError, "declares fixture/Default, expected fixture/Mismatch"):
                    cp.get("fixture/Mismatch")

    def test_multi_release_versions_and_jmod(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            for mr in (False, True):
                archive = root / f"mr-{mr}.jar"
                with ZipFile(archive, "w") as jar:
                    # A continuation in the main section is significant. An MR
                    # property in an individual section must be ignored.
                    header = b"mUlTi-ReLeAsE: tr\r\n ue\r\n"
                    main = header if mr else b""
                    jar.writestr("META-INF/MANIFEST.MF", b"Manifest-Version: 1.0\r\n" + main
                                 + b"\r\nName: fixture/Default.class\r\n" + header + b"\r\n")
                    jar.writestr("fixture/Default.class", ClassBytes().finish())
                    for version in (21, 22, 9, 8):
                        jar.writestr(f"META-INF/versions/{version}/fixture/Default.class",
                                     ClassBytes().finish(superclass=f"fixture/V{version}"))
                for release, version in [(8, None), (17, 9), (21, 21), (23, 22)]:
                    with self.subTest(mr=mr, release=release), ClassPath([archive], java_release=release) as cp:
                        expected = f"fixture/V{version}" if mr and version else "java/lang/Object"
                        self.assertEqual(list(cp.names()), ["fixture/Default"])
                        self.assertEqual(cp.get("fixture/Default").super_name, expected)
            jmod = root / "java.base.jmod"
            jmod.write_bytes(b"JM\x01\x00")
            with ZipFile(jmod, "a") as jar:
                jar.writestr("classes/java/lang/Object.class", ClassBytes().finish("java/lang/Object", None))
                jar.writestr("other/Unused.class", b"ignored")
            with ClassPath([jmod]) as cp:
                self.assertEqual(list(cp.names()), ["java/lang/Object"])
                self.assertEqual(cp.get("java/lang/Object").origin, f"{jmod}!/classes/java/lang/Object.class")


class TinyParserTest(unittest.TestCase):
    def test_official_descriptors_are_converted_for_direct_member_lookup(self):
        tiny = TinyMappings.parse(
            "tiny\t2\t0\tofficial\tintermediary\tnamed\n"
            "c\ta/F\ta/class_1\tfixture/Source\n"
            "\tc\ta class comment\n"
            "\tf\tI\tx\tfield_1\tcount\n"
            "\tm\t([[La/T;J)La/F;\ta\tmethod_1\tmove\n"
            "\t\tp\t1\t\t\targ\n"
            "\t\t\tc\ta parameter comment\n"
            "\tm\t(I)I\ta\tmethod_2\tmove\n"
            "\tm\t()V\t<clinit>\t<clinit>\n"
            "c\ta/T\ta/class_2\tfixture/Target\n"
            "c\ta/U\ta/class_3\t\n"
            "\tm\t()V\tb\tmethod_3\tmiss\n"
        )
        self.assertEqual(tiny.map_class("fixture/Source"), "a/class_1")
        self.assertEqual(tiny.map_class("fixture/Missing"), "fixture/Missing")
        self.assertEqual(tiny.map_descriptor("([[Lfixture/Target;Loutside/Other;J)Lfixture/Source;"),
                         "([[La/class_2;Loutside/Other;J)La/class_1;")
        self.assertEqual(tiny.map_descriptor("[Lfixture/Source;"), "[La/class_1;")
        self.assertEqual(tiny.map_method("fixture/Source", "move", "([[Lfixture/Target;J)Lfixture/Source;"), "method_1")
        self.assertEqual(tiny.map_method("fixture/Source", "move", "(I)I"), "method_2")
        self.assertIsNone(tiny.map_method("fixture/Source", "move", "([[La/T;J)La/F;"))
        self.assertIsNone(tiny.map_method("fixture/Source", "<clinit>", "()V"))
        self.assertIsNone(tiny.map_method("fixture/Source", "miss", "()V"))

    def test_two_namespaces_in_either_order_and_escaped_names(self):
        for namespace_order, classes, names in (
            ("intermediary\tnamed", "demo/c_1\tdemo/Named", "m_1\tback\\\\slash"),
            ("named\tintermediary", "demo/Named\tdemo/c_1", "back\\\\slash\tm_1"),
        ):
            with self.subTest(order=namespace_order):
                desc = "(Ldemo/" + classes.split("/", 1)[1].split("\t")[0] + ";)V"
                mapping = TinyMappings.parse(f"tiny\t2\t0\t{namespace_order}\n\tescaped-names\n"
                                             f"c\t{classes}\n\tm\t{desc}\t{names}\n")
                self.assertEqual(mapping.map_method("demo/Named", "back\\slash", "(Ldemo/Named;)V"), "m_1")

    def test_error_context_for_header_conflicts_and_descriptors(self):
        with self.assertRaisesRegex(ValueError, "Tiny v2.0"):
            TinyMappings.parse("v1\tnamed\tintermediary")
        with self.assertRaisesRegex(ValueError, "distinct namespaces"):
            TinyMappings.parse("tiny\t2\t0\tofficial\tnamed")
        header = "tiny\t2\t0\tintermediary\tnamed\n"
        with self.assertRaisesRegex(ValueError, "Tiny line 3: conflicting mapping"):
            TinyMappings.parse(header + "c\ta\tx\nc\tb\tx\n")
        with self.assertRaisesRegex(ValueError, "Tiny line 3: invalid method descriptor"):
            TinyMappings.parse(header + "c\ta\tx\n\tm\t(V)V\tm_1\ttest\n")
        tiny = TinyMappings.parse(header)
        for desc in ("V", "(I)", "([V)V", "Lname", "Igarbage", "(I)Vgarbage"):
            with self.subTest(desc=desc), self.assertRaises(ValueError):
                tiny.map_descriptor(desc)


if __name__ == "__main__":
    unittest.main()
