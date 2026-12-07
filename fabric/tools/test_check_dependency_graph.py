import json
import unittest
from io import BytesIO
from zipfile import ZipFile

from check_dependency_graph import inspect


def mod_jar(mod_id, *, aliases=(), nested=None, declare=True):
    stream = BytesIO()
    metadata = {'schemaVersion': 1, 'id': mod_id, 'version': '1', 'provides': list(aliases)}
    if nested and declare:
        metadata['jars'] = [{'file': name} for name in nested]
    with ZipFile(stream, 'w') as jar:
        jar.writestr('fabric.mod.json', json.dumps(metadata))
        for name, child in (nested or {}).items():
            jar.writestr(name, child)
    return stream.getvalue()


class DependencyGraphTest(unittest.TestCase):
    def scan(self, archive, ids=None):
        with ZipFile(BytesIO(archive)) as jar:
            return inspect(jar, 'test', ids if ids is not None else {})

    def test_walks_transitive_nesting_and_records_aliases(self):
        ids = {}
        leaf = mod_jar('leaf', aliases=('leaf_alias',))
        middle = mod_jar('middle', nested={'META-INF/jars/leaf.jar': leaf})
        self.scan(mod_jar('root', nested={'META-INF/jars/middle.jar': middle}), ids)
        self.assertEqual(set(ids), {'root', 'middle', 'leaf', 'leaf_alias'})

    def test_rejects_top_level_and_nested_duplicates(self):
        ids = {}
        self.scan(mod_jar('same'), ids)
        with self.assertRaisesRegex(ValueError, 'duplicate mod ID or alias same'):
            self.scan(mod_jar('parent', nested={'META-INF/jars/child.jar': mod_jar('same')}), ids)

    def test_rejects_alias_collision(self):
        with self.assertRaisesRegex(ValueError, 'duplicate mod ID or alias original'):
            self.scan(mod_jar('original', nested={'META-INF/jars/duplicate.jar':
                                                 mod_jar('duplicate', aliases=('original',))}))

    def test_rejects_hidden_jar(self):
        with self.assertRaisesRegex(ValueError, 'undeclared nested jar'):
            self.scan(mod_jar('parent', nested={'META-INF/jars/unlisted.jar': mod_jar('child')}, declare=False))
