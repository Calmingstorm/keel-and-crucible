"""Python-only verifier tests; no compiler, Gradle or game process is needed."""

from io import BytesIO
import hashlib
from pathlib import Path
import struct
import tempfile
import unittest
import warnings
import zipfile

import check_jar as check


def archive(entries):
    data = BytesIO()
    with zipfile.ZipFile(data, "w") as jar:
        for name, content in entries:
            jar.writestr(name, content)
    return zipfile.ZipFile(data)


def classfile(name, *, interfaces=(), constants=(), annotations=None, methods=()):
    """Minimal JVM class/annotation writer for synthetic constant-pool tests."""
    pool = []

    def constant(tag, value):
        pool.append(bytes((tag,)) + value)
        return u2(len(pool))

    def text(value):
        encoded = value.encode("utf-8", errors="surrogatepass").replace(b"\0", b"\xc0\x80")
        return constant(1, u2(len(encoded)) + encoded)

    def clazz(value):
        return constant(7, text(value))

    def element(value):
        if isinstance(value, str):
            return b"s" + text(value)
        if isinstance(value, int):
            return b"I" + constant(3, struct.pack(">i", value))
        if isinstance(value, list):
            return b"[" + u2(len(value)) + b"".join(map(element, value))
        tag, value = value
        if tag == "class":
            return b"c" + text(value)
        return b"@" + annotation(tag, value)

    def annotation(kind, attributes):
        return text(kind) + u2(len(attributes)) + b"".join(text(k) + element(v) for k, v in attributes.items())

    def annotation_attribute(attributes):
        if not attributes:
            return u2(0)
        payload = u2(len(attributes)) + b"".join(annotation(k, v) for k, v in attributes.items())
        return u2(1) + text("RuntimeInvisibleAnnotations") + struct.pack(">I", len(payload)) + payload

    def u2(n):
        return struct.pack(">H", n)

    body = u2(0x0021) + clazz(name) + clazz("java/lang/Object")
    body += u2(len(interfaces)) + b"".join(map(clazz, interfaces)) + u2(0)  # no fields
    body += u2(len(methods))
    for method, descriptor, attributes in methods:
        body += u2(0x0101) + text(method) + text(descriptor) + annotation_attribute(attributes)
    body += annotation_attribute(annotations)
    for value in constants:
        constant(8, text(value))  # string constant, can also carry a signature/reference
    return struct.pack(">IHHH", 0xCAFEBABE, 0, 65, len(pool) + 1) + b"".join(pool) + body


class LinkageTests(unittest.TestCase):
    def scan(self, *references):
        paths = {side: value.replace(".", "/") for side, value in check.ENTRYPOINTS.items()}
        helper = "org/example/sideowned/Renderer"
        property_bytes = classfile(check.PROJECTED_CLASS, constants=references)
        common_bytes = classfile(paths["main"], interfaces=["net/fabricmc/api/ModInitializer"])
        client_bytes = classfile(paths["client"], interfaces=["net/fabricmc/api/ClientModInitializer"],
                                 constants=["net/minecraft/class_1092", "net/minecraft/client/Minecraft", helper])
        exports = [(paths["main"], common_bytes), (paths["client"], client_bytes),
                   (helper, classfile(helper)), (check.PROJECTED_CLASS, property_bytes)]
        with archive((path + ".class", data) for path, data in exports) as jar:
            classes = check.classfiles(jar, check.names(jar), set())
            metadata = {"entrypoints": {side: [value] for side, value in check.ENTRYPOINTS.items()}}
            return check.check_client_links(classes, metadata, {"common": set(), "client": set()},
                                            {helper}, {"net/minecraft/class_1092"})

    def test_checks_both_namespaces_and_client_output_ownership(self):
        for ref in ("net.minecraft.client.Minecraft", "()Lnet/minecraft/class_1092;",
                    "Ljava/util/List<Lorg/example/sideowned/Renderer;>;", "org.example.sideowned.Renderer$Nested",
                    "com.gregtechceu.gtceu.fabric.GTFabricClient", "com.gregtechceu.gtceu.client.MissingRenderer",
                    "net.fabricmc.fabric.api.event.client.SomeEvent"):
            with self.subTest(ref=ref), self.assertRaisesRegex(check.CheckError, "references client-only class"):
                self.scan(ref)

    def test_passes_common_and_does_not_match_class_name_prefix(self):
        classes = self.scan("(Lnet/minecraft/class_5350;)V", "org.example.sideowned.RendererFactory", "a\0\ud800")
        self.assertEqual(len(classes), 2)

    def test_rejects_forge_reference(self):
        with self.assertRaisesRegex(check.CheckError, "references Forge/NeoForge class"):
            self.scan("net.neoforged.fml.ModContainer")


class StructureTests(unittest.TestCase):
    def test_hook_annotation_not_just_needles_in_the_pool(self):
        for hook, targets in check.HOOKS.items():
            for target, method, descriptor in targets:
                with self.subTest(hook=hook, method=method):
                    cls = hook.replace(".", "/")
                    mixin = {check.MIXIN: {"value": [("class", "L" + target + ";")]}}
                    head = {"method": [method + descriptor], "at": [(check.AT, {"value": "HEAD"})],
                            "require": 1, "expect": 1, "allow": 1}
                    make = lambda injection: check.JavaClass(classfile(
                        cls, annotations=mixin, methods=[("callback", "()V", {check.INJECT: injection})],
                        constants=[method + descriptor, "HEAD"]))
                    check.hook_annotation(make(head), (target, method, descriptor))
                    for mutation in ({"method": [method + "()V"]}, {"require": 0},
                                     {"at": [(check.AT, {"value": "TAIL"})]}):
                        with self.assertRaisesRegex(check.CheckError, "expected .*@Inject|expected .*HEAD injection"):
                            check.hook_annotation(make(head | mutation), (target, method, descriptor))

    def test_rejects_bad_classfile(self):
        with self.assertRaisesRegex(check.CheckError, "truncated class data"):
            check.JavaClass(classfile("org/example/Main")[:-1])

    def test_paths_are_unique_and_safe(self):
        with warnings.catch_warnings():
            warnings.simplefilter("ignore", UserWarning)
            with archive([("fabric.mod.json", "first"), ("fabric.mod.json", "second")]) as jar:
                with self.assertRaisesRegex(check.CheckError, "duplicate ZIP entry"):
                    check.names(jar)
        with archive([("assets/../LICENSE", "bad")]) as jar:
            with self.assertRaisesRegex(check.CheckError, "unsafe ZIP entry"):
                check.names(jar)

    def test_forge_and_fixture_resources(self):
        fixtures = {"data/gtceu/structure/specific_root_test.nbt"}
        for name in ("META-INF/neoforge.mods.toml", "META-INF/jarjar/metadata.json", "META-INF/accesstransformer.cfg",
                     "META-INF/services/net.neoforged.neoforgespi.locating.IModFileCandidateLocator",
                     "other/gtceu-runtime-fixtures.json", "net/calmingstorm/kcproof/replay/Fixture.class",
                     "data/gtceu/structure/specific_root_test.nbt", "META-INF/jars/component.jar"):
            with self.subTest(name=name):
                self.assertIsNotNone(check.forbidden_entry(name, fixtures))


class AssetTests(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.extra_art = "assets/gtceu/models/widget.png"
        self.retired = b"an old sprite with no verified grant"
        self.assets = {name: b"audited bytes" for name in check.BASE_ASSETS | check.FONT_SHEETS}
        self.assets["assets/gtceu/textures/font/LICENSE.txt"] = b"font grant"
        self.assets[self.extra_art] = b"replacement sprite"
        for path, content in self.assets.items():
            self.write("src/main/resources/" + path, content)
        self.legal = {"LICENSE": b"LGPL", "COPYING": b"GPL", "licenses/Component.txt": b"MIT",
                      "NOTICE": b"`assets/gtceu/textures/font/LICENSE.txt` and `licenses/Component.txt`"}
        for path, content in self.legal.items():
            self.write(path, content)
        digest = hashlib.sha256(self.retired).hexdigest()
        rows = "jar_path\tretired_sha256\n" + "".join(
            f"{name}\t{digest}\n" for name in sorted(check.FONT_SHEETS | {self.extra_art}))
        self.write("docs/art/replaced.tsv", rows.encode())
        self.packaged = self.legal | self.assets

    def write(self, path, content):
        path = self.root / path
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(content)

    def verify(self, profile):
        with archive(self.packaged.items()) as jar:
            return check.check_release_assets(jar, check.names(jar), profile, self.root)

    def test_full_requires_replacements_not_required_by_bootstrap(self):
        self.assertEqual(self.verify("full"), (3, 3))
        del self.packaged[self.extra_art]
        self.assertEqual(self.verify("bootstrap"), (2, 3))
        with self.assertRaisesRegex(check.CheckError, "full profile: missing 1 audited replacement"):
            self.verify("full")

    def test_bootstrap_still_requires_both_font_sheets(self):
        del self.packaged[sorted(check.FONT_SHEETS)[0]]
        with self.assertRaisesRegex(check.CheckError, "bootstrap profile: missing 1 audited replacement"):
            self.verify("bootstrap")

    def test_asset_bytes_and_license_inventory(self):
        for path, diagnostic in (("NOTICE", "incorrect license"), ("licenses/Stale.txt", "license inventory"),
                                 ("assets/gtceu/lang/zh_cn.json", "incorrect .*resource bytes"),
                                 (self.extra_art, "incorrect audited replacement")):
            with self.subTest(path=path), self.assertRaisesRegex(check.CheckError, diagnostic):
                self.packaged = self.legal | self.assets | {path: b"stale"}
                self.verify("bootstrap")

    def test_retired_asset_hidden_under_unrelated_path(self):
        self.packaged["assets/another-mod/safe-looking.txt"] = self.retired
        with self.assertRaisesRegex(check.CheckError, "retired asset bytes"):
            self.verify("bootstrap")


if __name__ == "__main__":
    unittest.main()
