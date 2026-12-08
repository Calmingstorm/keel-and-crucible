from hashlib import sha256
import json
from pathlib import Path
import tempfile
import unittest

from project_tags import ProjectionError, inventory, native_tags, project, read_index


TOOLS = Path(__file__).resolve().parent
REPO = TOOLS.parents[1]


class TagProjectionTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.work = Path(tmp.name)
        self.repo = self.work / "repo"
        self.out = self.work / "output"
        self.profile = self.work / "profile.json"
        self.index = self.work / "registries.tsv"
        self.tags = self.work / "tag-keys.tsv"
        for base in ("src/main/resources", "src/generated/resources"):
            (self.repo / base).mkdir(parents=True)
        self.index.write_text("registry\tid\nminecraft:block\tminecraft:stone\n", encoding="utf-8")

    def source(self, name, text, folder="block", root="generated"):
        path = f"data/example/tags/{folder}/{name}.json"
        file = self.repo / f"src/{root}/resources" / path
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_text(text, encoding="utf-8")
        return path, file

    def policy(self, *includes, defer=None):
        self.profile.write_text(json.dumps({
            "schema": 1, "inventorySha256": inventory(native_tags(self.repo)),
            "include": dict.fromkeys(includes, "reviewed in test"),
            "defer": {"*": "reviewed, outside fixture scope"} if defer is None else defer,
        }), encoding="utf-8")

    def test_project_pinned_repo_and_scope(self):
        report = project(REPO, TOOLS / "f08-tags.json", TOOLS / "f08-vanilla-registries.tsv", self.out,
                         TOOLS / "f08-external-tags.tsv", [TOOLS / "f08-potion-registries.tsv"])
        self.assertEqual((5, 193), (report["included"], report["deferred"]))
        selected = {(f["registry"], f["tag"]) for f in report["files"] if f["action"] == "include"}
        self.assertEqual(read_index(TOOLS / "f08-tag-scope.tsv", "tag"), selected)
        emitted = sorted(p for p in self.out.rglob("*") if p.is_file())
        self.assertEqual(5, len(emitted))
        for f in emitted:
            self.assertEqual((REPO / "src/generated/resources" / f.relative_to(self.out)).read_bytes(), f.read_bytes())
        charcoal = next(f for f in report["files"] if f["tag"] == "gtceu:charcoal_pile_igniter_walls")
        self.assertEqual("include", charcoal["action"])

    def test_replace_order_and_optional_entries_preserved_byte_for_byte(self):
        sample, source = self.source("keep", '''{
  "replace": true,
  "values": ["minecraft:stone", {"id":"#missing:floors","required":false},
             {"id":"missing:stair","required":false}, {"id":"stone"}]
}''', root="main")
        unused, _ = self.source("defer", '{"values":["absent:not_real"]}')
        self.policy(sample)
        report = project(self.repo, self.profile, self.index, self.out)
        self.assertEqual(source.read_bytes(), (self.out / sample).read_bytes())
        self.assertFalse((self.out / unused).exists())
        self.assertEqual(sha256(source.read_bytes()).hexdigest(),
                         next(f["sha256"] for f in report["files"] if f["action"] == "include"))

    def test_required_members_need_right_registry_and_required_children_cannot_be_deferred(self):
        keep, _ = self.source("keep", '{"values":["#example:deferred",{"id":"example:unregistered"}]}')
        self.source("deferred", '{"values":["stone"]}')
        self.policy(keep)
        self.index.write_text("registry\tid\nminecraft:item\texample:unregistered\n", encoding="utf-8")
        with self.assertRaisesRegex(ProjectionError, "(?s)missing required minecraft:block.*#example:deferred"
                                                     ".*missing required minecraft:block.*example:unregistered"):
            project(self.repo, self.profile, self.index, self.out)
        self.assertFalse(self.out.exists())

    def test_empty_or_optional_only_tag_still_needs_a_verified_target_registry(self):
        keep, _ = self.source("keep", '{"values":[{"id":"example:absent","required":false}]}',
                              folder="gtceu/tag_prefix")
        self.source("unselected", '{"values":[]}')
        self.policy(keep)
        with self.assertRaisesRegex(ProjectionError, "no verified entries for target registry gtceu:tag_prefix"):
            project(self.repo, self.profile, self.index, self.out)
        self.assertFalse(self.out.exists())

    def test_required_nested_tags_need_selected_or_live_external_key(self):
        parent, _ = self.source("parent", '{"values":["#example:child","#c:externally_bound"]}')
        child, _ = self.source("child", '{"values":["stone"]}')
        self.source("unselected", '{"values":[]}')
        self.policy(parent, child)
        self.tags.write_text("registry\ttag\nminecraft:item\tc:externally_bound\n", encoding="utf-8")
        with self.assertRaisesRegex(ProjectionError, "missing required minecraft:block reference #c:externally_bound"):
            project(self.repo, self.profile, self.index, self.out, self.tags)
        self.tags.write_text("registry\ttag\nminecraft:block\tc:externally_bound\n", encoding="utf-8")
        project(self.repo, self.profile, self.index, self.out, self.tags)
        self.assertTrue((self.out / child).is_file())

    def test_rejects_cycles_even_with_optional_edge_without_dropping_content(self):
        a, _ = self.source("a", '{"values":["#example:b"]}')
        b, _ = self.source("b", '{"values":[{"id":"#example:a","required":false}]}')
        self.source("unselected", '{"values":[]}')
        self.policy(a, b)
        with self.assertRaisesRegex(ProjectionError, "Cycle in projected tag dependencies"):
            project(self.repo, self.profile, self.index, self.out)

    def test_unsupported_loader_extensions_fail_if_selected(self):
        for field, value in (("neoforge:conditions", []), ("fabric:load_conditions", [])):
            with self.subTest(field=field):
                keep, _ = self.source("keep", json.dumps({field: value, "values": ["stone"]}))
                self.source("unselected", '{"values":[]}')
                self.policy(keep)
                with self.assertRaisesRegex(ProjectionError, f"unsupported tag fields .*{field}"):
                    project(self.repo, self.profile, self.index, self.out)

    def test_removals_are_preserved_but_do_not_require_witnesses(self):
        keep, source = self.source("keep", '{"values":["stone"],"remove":["absent:x",{"id":"#absent:y"}]}')
        self.source("unselected", '{"values":[]}')
        self.policy(keep)
        project(self.repo, self.profile, self.index, self.out)
        self.assertEqual(source.read_bytes(), (self.out / keep).read_bytes())

    def test_malformed_removal_fails_projection(self):
        keep, _ = self.source("keep", '{"values":["stone"],"remove":"stone"}')
        self.source("unselected", '{"values":[]}')
        self.policy(keep)
        with self.assertRaisesRegex(ProjectionError, "remove must be a list"):
            project(self.repo, self.profile, self.index, self.out)

    def test_native_edits_additions_and_deletions_all_fail_until_reviewed(self):
        keep, source = self.source("keep", '{"values":["stone"]}')
        _, deferred = self.source("deferred", '{"values":[]}')
        self.policy(keep)
        _, new = self.source("new", '{"values":[]}')
        with self.assertRaisesRegex(ProjectionError, "inventory drift"):
            project(self.repo, self.profile, self.index, self.out)
        new.unlink()
        deferred.unlink()
        with self.assertRaisesRegex(ProjectionError, "inventory drift"):
            project(self.repo, self.profile, self.index, self.out)
        self.source("deferred", '{"values":[]}')
        source.write_text('{"values":["minecraft:stone"]}', encoding="utf-8")
        with self.assertRaisesRegex(ProjectionError, "inventory drift"):
            project(self.repo, self.profile, self.index, self.out)

    def test_no_duplicate_native_resource_or_stale_output(self):
        keep, _ = self.source("keep", '{"values":["stone"]}')
        _, duplicate = self.source("keep", '{"values":["stone"]}', root="main")
        with self.assertRaisesRegex(ProjectionError, "Duplicate native resource"):
            native_tags(self.repo)
        duplicate.unlink()
        self.source("unselected", '{"values":[]}')
        self.policy(keep)
        self.out.mkdir()
        sentinel = self.out / "stale"
        sentinel.touch()
        with self.assertRaises(FileExistsError):
            project(self.repo, self.profile, self.index, self.out)
        self.assertTrue(sentinel.is_file())
        self.assertFalse((self.out / keep).exists())

    def test_explicit_deferral_and_valid_index_required(self):
        keep, _ = self.source("keep", '{"values":["stone"]}')
        self.source("unselected", '{"values":[]}')
        excluded, _ = self.source("excluded", '{"values":[]}')
        self.policy(keep, defer={excluded: "not portable"})
        with self.assertRaisesRegex(ProjectionError, "Missing explicit deferral.*unselected"):
            project(self.repo, self.profile, self.index, self.out)
        self.policy(keep)
        self.index.write_text("registry\tid\nminecraft:block\tminecraft:stone\nminecraft:block\tminecraft:stone\n",
                              encoding="utf-8")
        with self.assertRaisesRegex(ProjectionError, "Duplicate id"):
            project(self.repo, self.profile, self.index, self.out)


if __name__ == "__main__":
    unittest.main()
