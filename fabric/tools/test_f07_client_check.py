"""Offline tests: synthetic Fabric screenshots, F03-format native controls, no JVM."""

import json
from pathlib import Path
import tempfile
import unittest

try:
    from PIL import Image, ImageDraw
except ModuleNotFoundError as exc:
    if exc.name != 'PIL':
        raise
    raise unittest.SkipTest('optional client evidence checks require Pillow') from exc

import f07_client_check as check


class VisualCheckTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.captures = Path(tmp.name) / 'fabric'
        self.native = Path(tmp.name) / 'native'
        self.out = Path(tmp.name) / 'checks'
        self.captures.mkdir()
        self.native.mkdir()
        self.background = Image.new('RGB', check.SIZE, (80, 80, 80))
        # Make the image non-uniform without affecting any comparison crop.
        for n in range(32):
            self.background.putpixel((n, 0), (n, n, n))

    def set_json(self, directory, name, data):
        (directory / name).write_text(json.dumps(data), encoding='utf-8')

    def make_camera(self, name):
        expected, observed = check.POSES.get(check.group(name), ((0, 100, 0, 0, 0),) * 2)
        return dict(expected_feet_yaw_pitch=expected, observed=observed, **check.HUD)

    def make_inputs(self, suite='core'):
        states = {
            'ebf-working': (150, 120, 100), 'ebf-suspended': (180, 160, 140),
            'ebf-texture-override': (240, 0, 240), 'ebf-model-override': (100, 205, 40),
            'ctm-connected': (120, 60, 120), 'pipe-connected': (180, 100, 100),
            'pipe-blocked': (80, 120, 120), 'pipe-painted': (110, 160, 130),
            'pipe-cover': (30, 80, 80), 'pipe-facade': (170, 170, 170),
        }
        for name in check.CORE | (check.PIPE if suite == 'full' else {}):
            self.set_json(self.captures, f'{name}.camera.json', self.make_camera(name))
            image = self.background.copy()
            if name in states:
                x, y, _, _ = check.REGIONS[check.group(name)]
                ImageDraw.Draw(image).rectangle((x, y, x + 15, y + 15), fill=states[name])
            image.save(self.captures / f'{name}.png')
        for left, right in check.PAIRS.items():
            _, observed = check.POSES[check.group(left)]
            player = dict(gamemode='spectator', dimension='minecraft:overworld',
                          position=dict(zip('xyz', observed)), yaw=observed[3], pitch=observed[4])
            self.set_json(self.native, f'{right}.player.json',
                          dict(isError=False, content=[dict(text=json.dumps(player))]))
            self.set_json(self.native, f'{right}.json', dict(screen='in-game', width=1280, height=720))
            # Intentionally large pixel disagreement with Fabric: native parity is not a test.
            self.background.point(lambda n: 255 - n).save(self.native / f'{right}.png')

    def test_core_assembles_matched_controls_without_testing_native_pixels(self):
        self.make_inputs()
        report = check.run(self.captures, self.native, self.out, 'core')
        self.assertEqual([], report['errors'])
        self.assertEqual('skipped (not captured)', report['cases']['fluid-tint']['status'])
        self.assertNotIn('pipe-cover', report['cases'])
        self.assertEqual({'matched'}, {entry['status'] for entry in report['native_controls'].values()})
        with Image.open(self.out / 'matched.png') as sheet:
            self.assertEqual((1280, 4 * 384), sheet.size)

    def test_exact_matched_pose_required(self):
        self.make_inputs()
        data = self.make_camera('ebf-working')
        data['observed'] = (4.85, 102.63, -6.5, 29.80, 15.33)
        self.set_json(self.captures, 'ebf-working.camera.json', data)
        report = check.run(self.captures, self.native, self.out, 'core')
        self.assertEqual('fail', report['status'])
        self.assertIn('exactly match F03', report['cases']['ebf-working']['error'])
        self.assertFalse((self.out / 'matched.png').exists())

    def test_wrong_color_does_not_satisfy_model_change(self):
        self.make_inputs()
        image = self.background.copy()
        x, y, _, _ = check.REGIONS['ebf']
        ImageDraw.Draw(image).rectangle((x, y, x + 15, y + 15), fill=(220, 200, 180))
        image.save(self.captures / 'ebf-model-override.png')
        report = check.run(self.captures, self.native, self.out, 'core')
        self.assertEqual('fail', report['status'])
        self.assertEqual(1, len(report['errors']))
        self.assertIn('EBF lime sentinel', report['errors'][0])

    def test_full_requires_pipe_cases_and_checks_fabric_delta(self):
        self.make_inputs('full')
        report = check.run(self.captures, self.native, self.out, 'full')
        self.assertEqual([], report['errors'])
        (self.captures / 'pipe-cover.png').unlink()
        self.background.save(self.captures / 'pipe-connected.png')
        report = check.run(self.captures, self.native, self.out, 'full')
        self.assertEqual('fail', report['status'])
        self.assertEqual('invalid', report['cases']['pipe-cover']['status'])
        self.assertTrue(any('pipe-disconnected -> pipe-connected' in msg for msg in report['errors']))


if __name__ == '__main__':
    unittest.main()
