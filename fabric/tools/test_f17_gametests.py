import tempfile
import unittest
from pathlib import Path
from xml.etree import ElementTree as ET

from check_f17_gametest import LOADER_REQUIRED, verify
from project_gametests import Test, manifest, parse, project, project_body, render


FABRIC = Path(__file__).resolve().parents[1]
CANONICAL = FABRIC.parent / 'src/test'
BASELINE = FABRIC / 'gametest/neoforge-1.21.1.tsv'


class ProjectionTests(unittest.TestCase):
    def test_canonical_registration_and_fixture_projection(self):
        with tempfile.TemporaryDirectory() as tmp:
            out = Path(tmp) / 'gen'
            project(CANONICAL / 'java', CANONICAL / 'resources', FABRIC / 'src/gametest/pilot/ProjectionPilot.java',
                    FABRIC / 'src/gametest/resources/fabric.mod.json', BASELINE, out, True)
            self.assertEqual((out / 'expected.tsv').read_bytes(), BASELINE.read_bytes())
            for fixture in (CANONICAL / 'resources').rglob('*'):
                if fixture.is_file():
                    clone = out / 'resources' / fixture.relative_to(CANONICAL / 'resources')
                    self.assertEqual(fixture.read_bytes(), clone.read_bytes(), fixture)
            wrapper = next((out / 'java').rglob('GeneratedGameTests.java')).read_text()
            self.assertEqual(wrapper.count('new TestFunction('), len(BASELINE.read_text().splitlines()))
            self.assertIn('FurnaceRecipeTest.furnaceCacheDoesNotCaptureOtherRawOre(helper)', wrapper)
            self.assertNotIn('ProjectionPilot', wrapper)
            snapshot = next((out / 'java').rglob('RecipeSnapshot.java')).read_text()
            self.assertIn('onServerStarted(MinecraftServer minecraftServer)', snapshot)
            self.assertIn('Recipe.CODEC.encodeStart', snapshot)
            test_utils = next((out / 'java').rglob('TestUtils.java')).read_text()
            self.assertIn('return GameTestPlayers.makeMockSurvivalServerPlayer(helper);', test_utils)

    def test_annotations_and_test_bodies(self):
        source = '''package example;
@PrefixGameTestTemplate(false)
@GameTestHolder(GTCEu.MOD_ID)
public class Suite {
    // @GameTest(template = "no")
    private String body = "@GameTest(template = \\\"also_no\\\")";
    /* @BeforeBatch(batch = "unused") */
    @BeforeBatch(batch = "GT")
    public static void setup(Level world) { seed(world); }
    @GameTest(template = "energy/lcr", batch = "GT", timeoutTicks = 12 + 1, setupTicks = 10L,
        required = false, attempts = 2, rotationSteps = 3, skyAccess = true)
    @TestHolder()
    @EmptyTemplate("5")
    public void testGT1a(GameTestHelper h) { h.succeed(); }
}
'''
        path = Path('Suite.java')
        tests, hooks, _ = parse(source, path, canonical=True)
        self.assertEqual(manifest(tests), 'test_gt_1_a\tfalse\tgtceu:energy/lcr\tGT\t13\t10\t'
                                         'COUNTERCLOCKWISE_90\tfalse\t2\t1\ttrue\n')
        registration = render(tests, hooks)
        self.assertIn('new example.Suite().testGT1a(helper)', registration)
        self.assertIn('example.Suite.setup(level)', registration)
        projected = project_body(source, path)
        self.assertNotIn('@TestHolder', projected)
        self.assertIn('public void testGT1a(GameTestHelper h) { h.succeed(); }', projected)
        self.assertIn('private String body = "@GameTest', projected)
        with self.assertRaisesRegex(ValueError, 'unsupported/wrongly typed'):
            parse(source.replace('attempts = 2', 'attempts = false'), path, canonical=True)
        with self.assertRaisesRegex(ValueError, 'holder/prefix'):
            parse(source.replace('PrefixGameTestTemplate(false)', 'PrefixGameTestTemplate(true)'), path, canonical=True)


class DiscoveryTests(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.expected, self.discovery, self.report = (Path(tmp.name) / p for p in ('expected', 'actual', 'report'))
        self.native = [Test('required_test', template='gtceu:empty'),
                       Test('wireless_transmitter_cover_test', required=False, template='gtceu:central_monitor')]
        self.expected.write_text(manifest([(test, '') for test in self.native]))
        self.tests = self.native + [Test(id_, template='fabric-gametest-api-v1:empty') for id_ in sorted(LOADER_REQUIRED)]

    def write_actual(self, discovery=None, cases=None, failed=None):
        self.discovery.write_text(manifest([(test, '') for test in (self.tests if discovery is None else discovery)]))
        report = ET.Element('testsuite')
        for test in self.tests if cases is None else cases:
            case = ET.SubElement(report, 'testcase', name=test.name, classname=test.template)
            if test.name == failed:
                ET.SubElement(case, 'skipped', message='optional failure')
        ET.ElementTree(report).write(self.report)

    def verify(self, *, canonical=True):
        return verify(self.report, self.discovery, self.expected, canonical=canonical)

    def test_allowlist_only_known_optional_failure(self):
        self.write_actual(failed='wireless_transmitter_cover_test')
        self.assertEqual(self.verify(), (1, len(self.tests), ['wireless_transmitter_cover_test']))
        with self.assertRaisesRegex(ValueError, 'did not pass'):
            self.verify(canonical=False)
        self.write_actual(failed='required_test')
        with self.assertRaisesRegex(ValueError, 'did not pass'):
            self.verify()

    def test_required_flag_and_fixture_cannot_drift(self):
        for replacement in (Test('required_test', False, 'gtceu:empty'), Test('required_test', template='gtceu:other')):
            self.write_actual(discovery=[replacement, *self.tests[1:]])
            with self.assertRaisesRegex(ValueError, 'metadata changed'):
                self.verify()

    def test_reject_phantom_duplicate_and_nonexecuted_cases(self):
        self.write_actual(discovery=self.tests[1:])
        with self.assertRaisesRegex(ValueError, 'missing discovered tests'):
            self.verify()
        self.write_actual(discovery=self.tests + [self.tests[0]])
        with self.assertRaisesRegex(ValueError, 'duplicate discovery'):
            self.verify()
        self.write_actual(cases=self.tests[1:])
        with self.assertRaisesRegex(ValueError, 'missing XML results'):
            self.verify()
        self.write_actual(cases=self.tests + [self.tests[0]])
        with self.assertRaisesRegex(ValueError, 'duplicate or undiscovered XML'):
            self.verify()


if __name__ == '__main__':
    unittest.main()
