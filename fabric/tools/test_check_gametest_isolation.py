import contextlib
from io import BytesIO, StringIO
import json
from pathlib import Path
import tempfile
import unittest
import warnings
import zipfile

from check_gametest_isolation import main


def metadata(mod_id="gtceu", **fields):
    return json.dumps({"schemaVersion": 1, "id": mod_id, **fields})


def write_jar(target, entries):
    with zipfile.ZipFile(target, "w") as jar:
        for name, data in entries:
            jar.writestr(name, data)


def nested_jar(*entries):
    data = BytesIO()
    write_jar(data, entries)
    return data.getvalue()


class IsolationTests(unittest.TestCase):
    HANDWRITTEN = "com/gregtechceu/gtceu/fabric/gametest/BootstrapGameTest.class"
    GENERATED = "com/gregtechceu/gtceu/common/GeneratedBridge$Inner.class"
    SUPPORT = "com/gregtechceu/gtceu/util/Services.class"
    RESOURCE = "META-INF/services/example.Service"
    STRUCTURE = "data/gtceu/structure/energy/lcr_ev_hv.nbt"
    RECIPE = "data/kc_gametest/recipe/flint_to_prismarine_shard.json"
    TAG = "data/c/tags/item/raw_materials/lead.json"

    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        root = Path(tmp.name)
        self.fixtures = root / "src/test/resources"
        self.java = root / "src/test/java"
        self.file(self.java, "com/gregtechceu/gtceu/data/recipe/RecipeSnapshot.java")
        self.outputs = [root / name for name in ("handwritten", "generated", "support", "resources")]
        self.named = root / "named.jar"
        self.remapped = root / "remapped.jar"
        for fixture in (self.STRUCTURE, self.RECIPE, self.TAG):
            self.file(self.fixtures, fixture)
        for path, output in zip((self.HANDWRITTEN, self.GENERATED, self.SUPPORT, self.RESOURCE), self.outputs):
            self.file(output, path)
        self.file(self.outputs[-1], "fabric.mod.json", metadata(
            "gtceu_fabric_gametest", entrypoints={"fabric-gametest": ["example.GameTest"]}))
        self.production(self.named)
        self.production(self.remapped)

    @staticmethod
    def file(root, name, data="content"):
        path = root / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(data, encoding="utf-8")

    @staticmethod
    def production(target, *extra, mod=None):
        write_jar(target, [("fabric.mod.json", mod if mod is not None else metadata()), *extra])

    def verify(self, *outputs):
        args = ["--named-jar", str(self.named), "--remapped-jar", str(self.remapped),
                "--fixtures", str(self.fixtures), "--canonical-java", str(self.java)]
        for output in outputs or self.outputs:
            args.extend(("--gametest-output", str(output)))
        with contextlib.redirect_stderr(StringIO()) as err, contextlib.redirect_stdout(StringIO()) as out:
            status = main(args)
        return status, out.getvalue(), err.getvalue()

    def test_passes_realistic_production_paths_and_unrelated_nested_mod(self):
        self.production(
            self.named,
            ("data/gtceu/structure/production.nbt", b"structure"),
            ("data/c/tags/item/raw_materials/tin.json", b"tag"),
            ("com/gregtechceu/gtceu/api/test/VoltageTest.class", b"class"),
            ("assets/gtceu/textures/gametest_icon.png", b"image"),
            ("META-INF/jars/dependency.jar", nested_jar(
                ("fabric.mod.json", metadata("fabric-gametest-api-v1")),
                ("net/fabricmc/fabric/api/gametest/v1/FabricGameTest.class", b"class"))),
            mod=metadata(depends={"fabric-api": "*"}, description="Documentation mentions GameTests."),
        )
        self.assertEqual(self.verify(), (0, "GameTest isolation passed for named and remapped JARs "
                                           "(3 canonical fixtures, 1 canonical Java paths, 4 dev output paths checked)\n", ""))

    def test_canonical_class_not_yet_compiled_by_pilot(self):
        path = "com/gregtechceu/gtceu/data/recipe/RecipeSnapshot$Entry.class"
        self.production(self.remapped, (path, b"class"))
        status, _, errors = self.verify()
        self.assertEqual(status, 1)
        self.assertIn(f"{path}: canonical GameTest class", errors)

    def test_all_canonical_fixture_types_checked_even_if_not_in_dev_outputs(self):
        self.production(self.named, (self.STRUCTURE, b"structure"), (self.TAG, b"changed tag"))
        self.production(self.remapped, (self.RECIPE, b"recipe"))
        status, _, errors = self.verify()
        self.assertEqual(status, 1)
        for jar, path in ((self.named, self.STRUCTURE), (self.named, self.TAG), (self.remapped, self.RECIPE)):
            self.assertIn(f"{jar}!/{path}: canonical GameTest fixture", errors)

    def test_all_dev_output_directories_checked_in_both_jars(self):
        self.production(self.named, (self.HANDWRITTEN, b"class"), (self.RESOURCE, b"service"))
        versioned = f"META-INF/versions/21/{self.GENERATED}"
        self.production(self.remapped, (versioned, b"remapped class"), (self.SUPPORT, b"class"))
        status, _, errors = self.verify()
        self.assertEqual(status, 1)
        for jar, path in ((self.named, self.HANDWRITTEN), (self.named, self.RESOURCE),
                          (self.remapped, versioned), (self.remapped, self.SUPPORT)):
            self.assertIn(f"{jar}!/{path}: dev GameTest output", errors)

    def test_game_test_namespace_without_matching_source_file(self):
        paths = ("data/kc_gametest/recipe/stale.json", "assets/gtceu_fabric_gametest/icon.png",
                 "com/gregtechceu/gtceu/fabric/gametest/Stale.class")
        self.production(self.named, *((path, b"stale") for path in paths))
        status, _, errors = self.verify()
        self.assertEqual(status, 1)
        for path in paths:
            self.assertIn(f"{path}: GameTest namespace", errors)

    def test_game_test_metadata_detected_without_packaged_classes(self):
        self.production(self.named, mod=metadata("gtceu_fabric_gametest"))
        self.production(self.remapped, mod=metadata(
            provides=["gtceu_fabric_gametest"], entrypoints={
                "fabric-gametest": [], "fabric-client-gametest": [],
                "main": [{"adapter": "default", "value": "com.gregtechceu.gtceu.util.Services::register"}],
            }))
        status, _, errors = self.verify()
        self.assertEqual(status, 1)
        self.assertIn("named JAR", errors)
        self.assertIn("remapped JAR", errors)
        self.assertEqual(errors.count("declares GameTest mod ID gtceu_fabric_gametest"), 2)
        self.assertIn("declares GameTest entrypoint fabric-gametest", errors)
        self.assertIn("declares GameTest entrypoint fabric-client-gametest", errors)
        self.assertIn("entrypoint main references GameTest class com.gregtechceu.gtceu.util.Services::register", errors)

    def test_recursive_nested_jars_and_duplicate_metadata_entries(self):
        inner = nested_jar((self.TAG, b"tag"), ("fabric.mod.json", metadata("gtceu_fabric_gametest")))
        outer = nested_jar(("lib/deep.jar", inner))
        with warnings.catch_warnings():
            warnings.simplefilter("ignore", UserWarning)
            self.production(self.remapped, ("deps/outer.jar", outer), ("fabric.mod.json", metadata()),
                            mod=metadata("gtceu_fabric_gametest"))
        status, _, errors = self.verify()
        self.assertEqual(status, 1)
        self.assertIn(f"{self.remapped}!/deps/outer.jar!/lib/deep.jar!/{self.TAG}: canonical GameTest fixture", errors)
        self.assertIn("lib/deep.jar!/fabric.mod.json: declares GameTest mod ID", errors)
        self.assertIn(f"{self.remapped}!/fabric.mod.json: declares GameTest mod ID", errors)

    def test_unreadable_nested_jar_or_invalid_metadata_fails_closed(self):
        self.production(self.named, ("deps/broken.jar", b"not a jar"))
        self.production(self.remapped, mod="[]")
        status, _, errors = self.verify()
        self.assertEqual(status, 1)
        self.assertIn("deps/broken.jar: cannot scan JAR", errors)
        self.assertIn(f"{self.remapped}!/fabric.mod.json: expected Fabric metadata", errors)

    def test_empty_or_incomplete_inventories_cannot_pass(self):
        status, _, errors = self.verify(*self.outputs[:-1])
        self.assertEqual(status, 1)
        self.assertIn("missing fabric.mod.json", errors)
        status, _, errors = self.verify(self.outputs[-1])
        self.assertEqual(status, 1)
        self.assertIn("no .class files", errors)
        status, _, errors = self.verify(*self.outputs, self.fixtures / "missing")
        self.assertEqual(status, 1)
        self.assertIn("expected a directory", errors)
        self.fixtures = self.fixtures.parent / "empty"
        self.fixtures.mkdir()
        status, _, errors = self.verify()
        self.assertEqual(status, 1)
        self.assertIn("no canonical GameTest fixture files", errors)


if __name__ == "__main__":
    unittest.main()
