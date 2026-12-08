#!/usr/bin/env python3
"""K11 exact F03/F07 camera controls, inside the staged, isolated F07 client only."""
import argparse
from pathlib import Path

from f07_client_capture import CAMERAS, DEFAULT_GAME, SCRATCH, Run

BLOOM = '20.5 99.0 -4.0 0 2'


def bloom(run):
    for command in (
        'forceload add 15 -9 26 6',
        'fill 15 96 -8 25 106 5 minecraft:black_concrete hollow',
        'fill 17 98 2 23 104 2 minecraft:gray_concrete',
        'setblock 20 100 0 kc_f07_test:k11_lamp',
        'setblock 22 100 -1 minecraft:gray_stained_glass',
    ):
        run.cmd(command)
    for settings in ('fancy', 'fabulous'):
        for mode, suffix in (('disabled', 'global-off'), ('unreal', 'on')):
            run.cmd(f'k11graphics {settings} {mode}', f'K11 graphics {settings.upper()} bloom {mode.upper()}')
            run.photo(f'bloom-{settings}-{suffix}', BLOOM)
    run.reload()
    run.photo('bloom-fabulous-on-reload', BLOOM)
    run.cmd('k11graphics fancy unity', 'K11 graphics FANCY bloom UNITY')
    run.photo('bloom-fancy-unity', BLOOM)
    run.cmd('k11graphics fancy unreal', 'K11 graphics FANCY bloom UNREAL')
    run.cmd('setblock 20 100 -1 minecraft:black_concrete')
    run.photo('bloom-fancy-occluded-on', BLOOM)
    run.cmd('k11graphics fancy disabled', 'K11 graphics FANCY bloom DISABLED')
    run.photo('bloom-fancy-occluded-off', BLOOM)
    run.cmd('setblock 20 100 -1 minecraft:air')
    run.cmd('k11graphics fancy unreal', 'K11 graphics FANCY bloom UNREAL')
    run.cmd('setblock 20 100 0 kc_f07_test:k11_lamp_off')
    run.photo('bloom-fancy-inactive', BLOOM)


def ber(run):
    run.cmd('k11ber setup')
    for state, filename in (('empty', 'tank-empty'), ('partial', 'tank-24M-water'),
                            ('full', 'tank-full-water'), ('lava', 'tank-lava'), ('locked', 'tank-locked')):
        run.cmd(f'k11ber tank {state}')
        run.photo(filename, CAMERAS['tank'])
        if state == 'full':
            run.photo('tank-full-water-rear', '5.5 99.23 3.35 -180 6.96826')
    for subject, camera, modes in (
        ('super', '3.5 99.23 -2.35 0 6.96826', (('empty', 'super-tank-empty'), ('partial', 'super-tank-1.5M-water'))),
        ('chest', '7.5 99.23 -2.35 0 6.96826', (('empty', 'quantum-chest-empty'), ('diamond', 'quantum-chest-32-diamonds'))),
        ('drum', '9.5 99.23 -2.35 0 6.96826', (('empty', 'drum-empty'), ('partial', 'drum-water'))),
        ('rotor', '19.5 101.7 -4.5 0 10', (('idle', 'rotor-idle'), ('working', 'rotor-working'))),
        ('boiler', '24.5 100.2 -5.4 0 3', (('idle', 'boiler-idle'), ('working', 'boiler-working'))),
        ('monitor', '27.5 100 -5.5 0 1', (('idle', 'monitor-idle'), ('working', 'monitor-working'))),
        ('fusion', '35.5 105 -7.5 0 24', (('idle', 'fusion-idle'), ('working', 'fusion-working'))),
        ('area', '50.5 102 -4.5 0 27', (('idle', 'area-idle'), ('working', 'area-working'))),
    ):
        for mode, name in modes:
            run.cmd(f'k11ber {subject} {mode}')
            run.photo(name, camera)
    run.cmd('k11ber tank partial')
    run.reload()
    run.photo('tank-24M-water-reloaded', CAMERAS['tank'])


def items(run):
    run.cmd('gamemode creative')
    for state, name in (('wrench', 'tool'), ('powered_wrench', 'powered-tool'), ('empty', 'cell-empty'),
                        ('water', 'cell-water'), ('lava', 'cell-lava'), ('variant', 'cell-variant'), ('tank', 'machine'),
                        ('tank_water', 'machine-water'),
                        ('chest', 'chest-empty'), ('chest_diamond', 'chest-diamond')):
        run.cmd('k11item ' + state)
        run.photo('held-' + name, '10.5 100 -4.5 0 8', gamemode='creative', hide_hud=False)
    run.cmd('k11item clear')
    run.cmd('gamemode spectator')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--out', type=Path, required=True)
    parser.add_argument('suites', nargs='*', metavar='suite')
    args = parser.parse_args()
    suites = {'bloom': bloom, 'ber': ber, 'items': items}
    if invalid := set(args.suites) - suites.keys():
        parser.error(f'unknown suites: {sorted(invalid)}')
    output = args.out.absolute()
    if output.resolve() != output or not output.is_relative_to(SCRATCH) or output.is_relative_to(DEFAULT_GAME):
        parser.error('evidence must be in the F07 scratch tree, outside the game')
    if not (DEFAULT_GAME / 'mods/.f07-stage.json').is_file():
        parser.error('isolated F07 client is not staged')
    output.mkdir(exist_ok=False)
    run = Run(DEFAULT_GAME, output)
    state = run.state()
    if state.get('gamemode') not in {'creative', 'spectator'} or state.get('dimension') != 'minecraft:overworld':
        raise RuntimeError('Expected the isolated creative or spectator overworld')
    run.cmd('f07scene setup')
    run.cmd('gamemode spectator')
    for suite in args.suites or ('ber', 'items', 'bloom'):
        suites[suite](run)


if __name__ == '__main__':
    main()
