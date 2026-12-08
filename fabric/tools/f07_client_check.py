#!/usr/bin/env python3
"""Offline F07 capture sanity checks and labelled F03 reference pairs (requires Pillow).

    python3 fabric/tools/f07_client_check.py --suite core --captures CAPTURES

Inputs are never edited. F03's native player and screenshot sidecars are read
directly; its requested poses/settings come from stage-world.py/native-control.sh.
Only Fabric-vs-Fabric pixels are tested. The native pairs are for human review.
"""

import argparse
import hashlib
import io
import json
import math
import sys
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw


DEFAULT_NATIVE = Path(__file__).resolve().parents[3] / 'kc-f03-render/native-reference/captures'
SIZE = (1280, 720)
HUD = {'hide_hud': True, 'fov': 50, 'max_width': 1280}
POSES = {
    # Command-space feet position + yaw/pitch, then F03's rounded YAMC observation.
    'ebf': ((4.85, 102.63, -6.5, 29.78546, 15.32675), (4.85, 102.63, -6.5, 29.79, 15.33)),
    'ctm': ((-4.05, 101.37, -5.2, 4.51399, 14.60602), (-4.05, 101.37, -5.2, 4.51, 14.61)),
    'tank': ((5.5, 99.23, -2.35, 0, 6.96826), (5.5, 99.23, -2.35, 0, 6.97)),
}
CORE = {
    'ebf-idle': 'Fixture controller shows the idle overlay.',
    'ebf-working': 'Working controller shows a different active overlay.',
    'ebf-suspended': 'Suspended controller shows a distinct paused overlay.',
    'ebf-idle-restored': 'Controller returns to its original idle appearance.',
    'ebf-after-reload': 'An ordinary resource reload keeps the idle appearance.',
    'ebf-texture-override': 'Magenta texture sentinel appears on the idle overlay.',
    'ebf-texture-restored': 'Removing the texture pack restores the idle overlay.',
    'ebf-model-override': 'Lime concrete model sentinel visibly changes the idle controller.',
    'ebf-model-restored': 'Removing the model pack restores the idle controller.',
    'ctm': 'Baseline CTM patch before the neighbor edit.',
    'ctm-connected': 'The neighbor edit changes the connected texture.',
    'ctm-restored': 'Undoing the neighbor edit restores the original CTM.',
    'ctm-after-reload': 'Resource reload keeps the restored CTM.',
    'tank-shell': 'Empty tank shell only; this does not check a fluid surface.',
}
PIPE = {
    'pipe-disconnected': 'Baseline disconnected pipe.',
    'pipe-connected': 'Connected arm is visible.',
    'pipe-blocked': 'Blocked connection looks different from connected.',
    'pipe-painted': 'Paint changes the pipe appearance.',
    'pipe-cover': 'Cover is visibly rendered.',
    'pipe-facade': 'Facade is visibly different from the cover.',
    'pipe-restored': 'Pipe returns to the disconnected baseline.',
}
OPTIONAL = {
    'item-tint': 'Inspect item tint visually; no automated color assertion.',
    'fluid-tint': 'Inspect fluid tint visually; no automated color assertion.',
}
PAIRS = {
    'ebf-idle': 'control-ebf-idle',
    'ebf-working': 'control-ebf-active',
    'ctm': 'control-ctm-idle',
    'tank-shell': 'control-tank-empty',
}
REGIONS = {
    'ebf': (650, 450, 722, 554),  # Controller only: exclude the neighboring animated hatch.
    'ctm': (570, 322, 625, 379),  # Already-present tile, not the added diagonal.
    'pipe': (320, 120, 960, 600),
}
PIXEL_THRESHOLD = 12


def read_json(path):
    return json.loads(path.read_text(encoding='utf-8'))


def pose_array(value, name):
    if (not isinstance(value, list) or len(value) != 5
            or not all(type(n) in (int, float) and math.isfinite(n) for n in value)):
        raise ValueError(f'{name}: expected five finite numbers [feet x, y, z, yaw, pitch]')
    return tuple(value)


def group(name):
    return name.split('-', 1)[0]


def fabric_camera(directory, name):
    path = directory / f'{name}.camera.json'
    metadata = read_json(path)
    if not isinstance(metadata, dict):
        raise ValueError(f'{path}: expected a JSON object')
    hud = {**HUD, 'hide_hud': name != 'item-tint'}
    for key, wanted in hud.items():
        got = metadata.get(key)
        if type(got) is not type(wanted) or got != wanted:
            raise ValueError(f'{path}: {key} must be {wanted!r}, got {got!r}')
    expected = pose_array(metadata.get('expected_feet_yaw_pitch'), f'{path}: expected pose')
    observed = pose_array(metadata.get('observed'), f'{path}: observed pose')
    if group(name) in POSES:
        if (expected, observed) != POSES[group(name)]:
            raise ValueError(f'{path}: pose must exactly match F03 {POSES[group(name)]}, '
                             f'got {(expected, observed)}')
    elif any(abs(a - b) > .03 for a, b in zip(expected, observed)):
        raise ValueError(f'{path}: camera did not settle, expected {expected}, got {observed}')
    if 'gamemode' in metadata and metadata['gamemode'] != ('creative' if name == 'item-tint' else 'spectator'):
        raise ValueError(f'{path}: unexpected camera gamemode')
    shot = directory / f'{name}.screenshot.json'
    if shot.exists():
        frame = read_json(shot)
        if (frame.get('screen'), frame.get('width'), frame.get('height')) != ('in-game', *SIZE):
            raise ValueError(f'{shot}: not a {SIZE} in-game capture')
    return expected, observed


def native_camera(directory, name, fabric_name):
    path = directory / f'{name}.json'
    shot = read_json(path)
    if not isinstance(shot, dict) or (shot.get('screen'), shot.get('width'), shot.get('height')) != (
            'in-game', *SIZE):
        raise ValueError(f'{path}: expected a 1280x720 in-game F03 screenshot')
    path = directory / f'{name}.player.json'
    payload = read_json(path)
    if payload['isError'] is not False:
        raise ValueError(f'{path}: YAMC player probe failed')
    player = json.loads(payload['content'][0]['text'])
    if player['gamemode'] != 'spectator' or player['dimension'] != 'minecraft:overworld':
        raise ValueError(f'{path}: expected an overworld spectator')
    observed = pose_array([player['position'][axis] for axis in 'xyz']
                          + [player['yaw'], player['pitch']], str(path))
    expected, original_observed = POSES[group(fabric_name)]
    if observed != original_observed:
        raise ValueError(f'{path}: expected exact F03 observation {original_observed}, got {observed}')
    return expected, observed


def load_capture(directory, name):
    path = directory / f'{name}.png'
    data = path.read_bytes()
    with Image.open(io.BytesIO(data)) as opened:
        if opened.format != 'PNG' or opened.size != SIZE:
            raise ValueError(f'{path}: expected 1280x720 PNG, got {opened.format} {opened.size}')
        if opened.n_frames != 1:
            raise ValueError(f'{path}: expected one frame')
        rgba = opened.convert('RGBA')
        if rgba.getchannel('A').getextrema() != (255, 255):
            raise ValueError(f'{path}: capture is not opaque')
        rgb = rgba.convert('RGB')
    if rgb.getcolors(16) is not None:
        raise ValueError(f'{path}: blank or nearly uniform capture (at most 16 distinct colors)')
    return rgb, hashlib.sha256(data).hexdigest()


def changed_pixels(first, second, region):
    diff = ImageChops.difference(first.crop(region), second.crop(region))
    red, green, blue = diff.split()
    maximum = ImageChops.lighter(ImageChops.lighter(red, green), blue)
    return sum(maximum.histogram()[PIXEL_THRESHOLD + 1:])


def sentinel_pixels(image, sentinel):
    crop = image.crop(REGIONS['ebf'])
    colors = crop.getcolors(crop.width * crop.height)
    if sentinel == 'magenta':
        return sum(n for n, (r, g, b) in colors if r > 150 and b > 150 and g < 65)
    return sum(n for n, (r, g, b) in colors if g >= 75 and g >= r + 32 and g >= b + 45)


def delta_rules(suite):
    # Localized and intentionally loose: enough to detect a change, not a golden screenshot.
    yield from (
        ('ebf-idle', 'ebf-working', 48, None),
        ('ebf-working', 'ebf-suspended', 48, None),
        ('ebf-idle', 'ebf-suspended', 48, None),
        ('ebf-idle', 'ebf-idle-restored', 0, 40),
        ('ebf-idle', 'ebf-after-reload', 0, 40),
        ('ebf-after-reload', 'ebf-texture-override', 48, None),
        ('ebf-idle', 'ebf-texture-restored', 0, 40),
        ('ebf-texture-restored', 'ebf-model-override', 48, None),
        ('ebf-idle', 'ebf-model-restored', 0, 40),
        ('ctm', 'ctm-connected', 20, None),
        ('ctm', 'ctm-restored', 0, 500),
        ('ctm', 'ctm-after-reload', 0, 500),
    )
    if suite == 'full':
        states = list(PIPE)
        for first, second in zip(states[:-2], states[1:-1]):
            yield first, second, 20, None
        yield 'pipe-disconnected', 'pipe-restored', 0, 500


def write_sheet(path, rows):
    width, height, label_height = 640, 360, 24
    sheet = Image.new('RGB', (width * 2, (height + label_height) * len(rows)), '#171717')
    draw = ImageDraw.Draw(sheet)
    for row_index, row in enumerate(rows):
        y = row_index * (height + label_height)
        for column, (label, image) in enumerate(row):
            x = column * width
            draw.text((x + 10, y + 6), label, fill='white')
            sheet.paste(image.resize((width, height), getattr(Image, 'Resampling', Image).LANCZOS),
                        (x, y + label_height))
    sheet.save(path)


def run(captures, native, out, suite):
    expectations = CORE | (PIPE if suite == 'full' else {})
    report = {
        'suite': suite,
        'scope': 'Fabric pixel sanity only; NeoForge matched poses are for visual review, not pixel parity.',
        'expected_settings': HUD,
        'cases': {}, 'native_controls': {}, 'checks': [], 'errors': [], 'artifacts': {},
    }
    images = {}
    cameras = {}
    native_images = {}
    errors = report['errors']
    input_errors = (OSError, ValueError, TypeError, KeyError, IndexError, OverflowError, Image.DecompressionBombError)

    for name, expectation in (expectations | OPTIONAL).items():
        entry = {'expectation': expectation, 'required': name in expectations}
        report['cases'][name] = entry
        if name in OPTIONAL and not any((captures / f'{name}{suffix}').exists()
                                        for suffix in ('.png', '.camera.json')):
            entry['status'] = 'skipped (not captured)'
            continue
        try:
            camera = fabric_camera(captures, name)
            image, sha = load_capture(captures, name)
        except input_errors as exc:
            entry.update(status='invalid', error=str(exc))
            errors.append(f'Fabric {name}: {exc}')
        else:
            cameras[name], images[name] = camera, image
            entry.update(status='validated', sha256=sha, expected_feet_yaw_pitch=camera[0], observed=camera[1])

    for fabric_name, name in PAIRS.items():
        try:
            camera = native_camera(native, name, fabric_name)
            image, sha = load_capture(native, name)
        except input_errors as exc:
            errors.append(f'NeoForge {name}: {exc}')
            report['native_controls'][name] = {'fabric': fabric_name, 'status': 'invalid', 'error': str(exc)}
            continue
        matched = cameras.get(fabric_name) == camera
        if not matched:
            errors.append(f'{name}: no exact validated Fabric match for {fabric_name}')
        else:
            native_images[name] = image
        report['native_controls'][name] = {
            'fabric': fabric_name, 'status': 'matched' if matched else 'unmatched', 'sha256': sha,
            'expected_feet_yaw_pitch': camera[0], 'observed': camera[1],
        }

    for first, second, minimum, maximum in delta_rules(suite):
        region = REGIONS[group(first)]
        label = f'{first} -> {second}'
        check = {'pair': [first, second], 'region': region, 'channel_delta_gt': PIXEL_THRESHOLD,
                 'min_changed': minimum, 'max_changed': maximum}
        report['checks'].append(check)
        if first not in images or second not in images:
            check['status'] = 'blocked (invalid input)'
            continue
        if cameras[first] != cameras[second]:
            check['status'] = 'invalid (different Fabric cameras)'
            errors.append(f'{label}: Fabric camera metadata differs')
            continue
        count = changed_pixels(images[first], images[second], region)
        passed = count >= minimum and (maximum is None or count <= maximum)
        check.update(status='pass' if passed else 'fail', changed_pixels=count)
        if not passed:
            errors.append(f'{label}: {count} changed pixels; expected '
                          f'{minimum}..{maximum if maximum is not None else "unbounded"}')

    for sentinel, names, minimum in (
        ('magenta', ('ebf-after-reload', 'ebf-texture-override', 'ebf-texture-restored'), 100),
        ('lime', ('ebf-texture-restored', 'ebf-model-override', 'ebf-model-restored'), 100),
    ):
        check = {'name': f'EBF {sentinel} sentinel', 'region': REGIONS['ebf'],
                 'expectation': f'Override adds >= {minimum} {sentinel} pixels; removal restores baseline count (±20)'}
        report['checks'].append(check)
        if any(name not in images for name in names):
            check['status'] = 'blocked (invalid input)'
            continue
        counts = {name: sentinel_pixels(images[name], sentinel) for name in names}
        baseline, override, restored = counts.values()
        passed = override - baseline >= minimum and abs(restored - baseline) <= 20
        check.update(status='pass' if passed else 'fail', sentinel_pixels=counts)
        if not passed:
            errors.append(f'{check["name"]}: {counts}; {check["expectation"]}')

    out.mkdir(parents=True, exist_ok=True)
    if len(native_images) == len(PAIRS):
        matched = out / 'matched.png'
        write_sheet(matched, [[(f'Fabric {left}', images[left]), (f'NeoForge {right}', native_images[right])]
                              for left, right in PAIRS.items()])
        report['artifacts']['matched'] = str(matched)
    if images:
        overview = out / 'fabric-cases.png'
        entries = [(f'Fabric {name}', image) for name, image in images.items()]
        write_sheet(overview, [entries[i:i + 2] for i in range(0, len(entries), 2)])
        report['artifacts']['fabric_cases'] = str(overview)
    report['status'] = 'fail' if errors else 'pass'
    return report


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument('--captures', required=True, type=Path, help='Fabric PNG and .camera.json directory')
    parser.add_argument('--native', type=Path, default=DEFAULT_NATIVE, help='F03 native capture directory')
    parser.add_argument('--out', type=Path, help='artifact directory (default: CAPTURES/visual-check)')
    parser.add_argument('--suite', choices=('core', 'full'), default='core', help='full also requires pipe and cover cases')
    args = parser.parse_args(argv)
    out = args.out or args.captures / 'visual-check'
    try:
        report = run(args.captures, args.native, out, args.suite)
        report_path = out / 'report.json'
        report_path.write_text(json.dumps(report, indent=2) + '\n', encoding='utf-8')
    except (OSError, ValueError) as exc:
        print(f'F07 visual check could not write evidence: {exc}', file=sys.stderr)
        return 1
    for name, case in report['cases'].items():
        print(f'{name}: {case["status"]}; expect {case["expectation"]}')
    for check in report['checks']:
        if 'changed_pixels' in check:
            print(f'{" -> ".join(check["pair"])}: {check["status"]}, {check["changed_pixels"]} changed pixels')
        if 'sentinel_pixels' in check:
            print(f'{check["name"]}: {check["status"]}, {check["sentinel_pixels"]}')
    for error in report['errors']:
        print(f'FAIL: {error}', file=sys.stderr)
    print(f'F07 {args.suite} visual sanity: {report["status"]}; {report_path}')
    return int(report['status'] != 'pass')


if __name__ == '__main__':
    sys.exit(main())
