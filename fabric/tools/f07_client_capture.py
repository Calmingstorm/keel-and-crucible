#!/usr/bin/env python3
"""Drive one real packaged F07 client through YAMC and retain PNG/log evidence."""
import argparse
from contextlib import contextmanager
from io import BytesIO
import json
from pathlib import Path
import re
import subprocess
import time
import zipfile

from PIL import Image

F03 = Path('/home/odin/projects/kc-f03-render')
SCRATCH = Path('/home/odin/projects/kc-f07-client')
DEFAULT_GAME = SCRATCH / 'game'
EBF_ASSET = 'assets/gtceu/models/block/machine/electric_blast_furnace.json'
EBF_TEXTURE = 'assets/gtceu/textures/block/multiblock/electric_blast_furnace/overlay_front_emissive.png'
CAMERAS = {
    'overview': '0.5 102.85 -13.5 0 12.39202',
    'ebf': '4.85 102.63 -6.5 29.78546 15.32675',
    'ctm': '-4.05 101.37 -5.2 4.51399 14.60602',
    'tank': '5.5 99.23 -2.35 0 6.96826',
    'pipe': '11.25 100.65 -1.8 28.07 27.02',
}
HUD = {'hide_hud': True, 'fov': 50, 'max_width': 1280}


class Run:
    def __init__(self, game, output):
        self.game = game
        self.output = output
        self.log = game / 'logs/latest.log'

    def y(self, *argv):
        return subprocess.check_output(['python3', str(F03 / 'tools/yamc.py'), str(self.game), *map(str, argv)], text=True)

    def call(self, tool, **args):
        result = json.loads(self.y('call', tool, json.dumps(args)))
        print(tool, args, result, flush=True)
        return result

    def cmd(self, command, witness=None):
        offset = self.log.stat().st_size
        self.call('run_command', command=command)
        if witness:
            self.wait_log(offset, witness)

    def wait_log(self, offset, pattern, seconds=35):
        deadline = time.monotonic() + seconds
        while time.monotonic() < deadline:
            with self.log.open('rb') as f:
                f.seek(offset)
                match = re.search(pattern, f.read().decode(errors='replace'), flags=re.MULTILINE)
            if match:
                print('Log witness:', match.group(0), flush=True)
                return
            time.sleep(.20)
        raise RuntimeError(f'No new log evidence for {pattern!r} at offset {offset}')

    def state(self):
        envelope = json.loads(self.y('state'))
        return json.loads(envelope['content'][0]['text'])

    def photo(self, name, camera, gamemode='spectator', hide_hud=True):
        self.cmd('tp @s ' + camera)
        expected = list(map(float, camera.split()))
        deadline = time.monotonic() + 15
        while time.monotonic() < deadline:
            state = self.state()
            actual = [state['position'][axis] for axis in ('x', 'y', 'z')] + [state['yaw'], state['pitch']]
            if all(abs(a - b) <= .03 for a, b in zip(expected, actual)) and state['gamemode'] == gamemode:
                break
            time.sleep(.25)
        else:
            raise RuntimeError(f'{name} camera did not settle: expected {expected}, got {actual}, state={state}')
        time.sleep(1.1)  # terrain mesh publication is asynchronous after packet receipt and teleport
        opts = {**HUD, 'hide_hud': hide_hud}
        print(self.y('shot', self.output / f'{name}.png', json.dumps(opts), '--meta',
                     self.output / f'{name}.screenshot.json').strip(), flush=True)
        path = self.output / f'{name}.png'
        with Image.open(path) as image:
            if image.size != (1280, 720) or image.format != 'PNG':
                raise RuntimeError(f'{name} is not a 1280x720 PNG')
        (self.output / f'{name}.camera.json').write_text(json.dumps({
            'expected_feet_yaw_pitch': expected, 'observed': actual, 'gamemode': gamemode, **opts,
        }, indent=2) + '\n')

    def shot(self, name, camera):
        self.photo(name, CAMERAS[camera])

    def reload(self):
        offset = self.log.stat().st_size
        self.call('reload', what='resources')
        self.wait_log(offset, r'\[Render thread/INFO\].*F07 client resources reloaded', seconds=60)
        time.sleep(3.0)  # the witness precedes Mojang's overlay fade and terrain submission

    @contextmanager
    def override(self, path, content):
        pack = self.game / 'resourcepacks/f07-reload'
        if not (pack / 'pack.mcmeta').is_file() or pack.resolve() != pack:
            raise RuntimeError(f'Not a prepared F07 reload pack: {pack}')
        target = pack / path
        if target.resolve() != target:
            raise RuntimeError(f'Unexpected symlink for reload target: {target}')
        target.parent.mkdir(parents=True, exist_ok=True)
        with target.open('xb') as f:
            f.write(content)
        try:
            self.reload()
            yield
        finally:
            target.unlink()
            self.reload()


def matrix(run, suite):
    run.cmd('gamemode spectator')
    run.cmd('tp @s 0.5 103 -6 0 10')
    time.sleep(1.5)
    run.cmd('f07scene setup', r'F07 scene setup$')
    run.shot('overview', 'overview')
    run.shot('ebf-idle', 'ebf')
    run.shot('ctm', 'ctm')
    run.shot('tank-shell', 'tank')
    run.cmd('f07scene corner on', r'F07 scene corner=on$')
    run.shot('ctm-connected', 'ctm')
    run.cmd('f07scene corner off', r'F07 scene corner=off$')
    run.shot('ctm-restored', 'ctm')
    for state, capture in [('working', 'ebf-working'), ('suspend', 'ebf-suspended'), ('idle', 'ebf-idle-restored')]:
        run.cmd(f'f07scene machine {state}', rf'\[Render thread/INFO\].*F07 client snapshot 0, 100, 0 {state}$')
        run.shot(capture, 'ebf')
    run.reload()
    run.shot('ebf-after-reload', 'ebf')
    run.shot('ctm-after-reload', 'ctm')
    texture = BytesIO()
    Image.new('RGBA', (16, 16), (240, 0, 240, 255)).save(texture, 'PNG')
    with run.override(EBF_TEXTURE, texture.getvalue()):
        run.shot('ebf-texture-override', 'ebf')
    run.shot('ebf-texture-restored', 'ebf')
    with zipfile.ZipFile(run.game / 'mods/f07-companion.jar') as z:
        model = json.loads(z.read(EBF_ASSET))
    model['variants']['recipe_logic_status=idle']['model'] = {
        'parent': 'minecraft:block/cube_all', 'textures': {'all': 'minecraft:block/lime_concrete'},
    }
    with run.override(EBF_ASSET, (json.dumps(model, indent=2) + '\n').encode()):
        run.shot('ebf-model-override', 'ebf')
    run.shot('ebf-model-restored', 'ebf')
    if suite == 'full':
        run.shot('pipe-disconnected', 'pipe')
        for state in ('connected', 'blocked', 'painted', 'cover', 'facade', 'disconnected'):
            run.cmd(f'f07scene pipe {state}', rf'\[Render thread/INFO\].*F07 client snapshot 9, 100, 1 {state}$')
            run.shot('pipe-' + ('restored' if state == 'disconnected' else state), 'pipe')
        run_tints(run)


def run_tints(run):
    """Extra appearance captures supplement the companion's strict color-provider checks."""
    run.wait_log(0, r'\[kc-f07-tint\] PASS registry providers', seconds=5)
    for command in (
        'fill -3 99 -1 3 100 2 minecraft:quartz_block',
        'fill -2 100 0 2 100 1 minecraft:air',
        'setblock 0 100 0 minecraft:quartz_block',
        'setblock 0 100 1 minecraft:quartz_block',
        'setblock -2 100 0 kc_f07_test:tint_fluid',
        'setblock 2 100 0 kc_f07_test:tint_fluid_variant',
    ):
        run.cmd(command)
        time.sleep(.20)
    run.photo('fluid-tint', '0.5 102 -4.5 0 24')
    run.cmd('gamemode creative')
    for slot, item in enumerate(('tint_material', 'tint_wire', 'tint_fluid_bucket', 'tint_fluid_variant_bucket')):
        run.cmd(f'item replace entity @s hotbar.{slot} with kc_f07_test:{item}')
        time.sleep(.20)
    # Vanilla creative camera has gravity, unlike the spectator poses. Stand on top of the platform.
    run.photo('item-tint', '0.5 100 -6.5 0 0', gamemode='creative', hide_hud=False)


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('--out', type=Path, required=True)
    p.add_argument('--game', type=Path, default=DEFAULT_GAME)
    p.add_argument('--suite', choices=['core', 'full'], default='full')
    args = p.parse_args()
    game = args.game.absolute()
    if game.resolve() != game or not game.is_relative_to(SCRATCH) or not (game / 'mods/.f07-stage.json').is_file():
        p.error('game must be a real staged directory in the dedicated scratch tree')
    output = args.out.absolute()
    if output.resolve() != output or not output.is_relative_to(SCRATCH) or output.is_relative_to(game):
        p.error('evidence must be outside game, in the dedicated scratch tree')
    output.mkdir(parents=True, exist_ok=False)
    run = Run(game, output)
    state = run.state()
    if state.get('gamemode') not in {'creative', 'spectator'} or state.get('dimension') != 'minecraft:overworld':
        raise RuntimeError('Expected the loaded disposable creative/spectator overworld')
    try:
        matrix(run, args.suite)
    finally:
        # Only selected witness lines, never unrelated YAMC/account logs.
        rows = (line for line in run.log.read_text(errors='replace').splitlines()
                if 'F07 ' in line or '[kc-f07-tint]' in line or 'Reloading ResourceManager' in line)
        (output / 'client-witness.log').write_text('\n'.join(rows) + '\n')


if __name__ == '__main__':
    main()
