#!/usr/bin/env python3
"""Run packaged F14 cases in fresh private, unpublished single-player worlds."""

import argparse
import fcntl
import hashlib
import json
import os
from pathlib import Path
import re
import resource
import shutil
import signal
import subprocess
import tempfile

import nbtlib

MC = '1.21.1'
LOADER = '0.16.14'
JAVA = Path('/usr/lib/jvm/java-21-openjdk-amd64/bin/java')
PINS = json.loads((Path(__file__).resolve().parents[2] / 'dependency-pins.json').read_text())
WORLD = 'K16-F14'
CASES = ('HELLO', 'MISSING', 'MISMATCH')


def sha256(path):
    with path.open('rb') as stream:
        return hashlib.file_digest(stream, 'sha256').hexdigest()


def cached_module(cache, group, artifact, version):
    (file,) = (cache / group / artifact / version).glob(f'*/{artifact}-{version}.jar')
    return file


def assets_and_classpath(profile, cache):
    # Read artifact metadata only, never launch arguments, accounts, config or saves from the donor.
    version_dir = profile / 'versions' / MC
    meta = json.loads((version_dir / f'{MC}.json').read_text())
    cp = [version_dir / f'{MC}.jar']
    for library in meta['libraries']:
        rules = library.get('rules', [])
        if rules and rules != [{'action': 'allow', 'os': {'name': 'linux'}}]:
            continue
        if library['name'].endswith(':linux-aarch_64'):
            continue
        cp.append(profile / 'libraries' / library['downloads']['artifact']['path'])
    for artifact in ('asm', 'asm-analysis', 'asm-commons', 'asm-tree', 'asm-util'):
        cp.append(cached_module(cache, 'org.ow2.asm', artifact, '9.8'))
    for artifact, version in (('sponge-mixin', '0.15.5+mixin.0.8.7'), ('intermediary', MC), ('fabric-loader', LOADER)):
        cp.append(cached_module(cache, 'net.fabricmc', artifact, version))
    if not all(p.is_file() for p in cp):
        raise ValueError(f'Missing classpath entries: {[p for p in cp if not p.is_file()]}')
    return profile / 'assets', meta['assetIndex']['id'], meta['logging']['client']['file']['id'], cp


def seed_world(template, game):
    from nbtlib import Byte, Float, Int, List, Long, String

    nbt = nbtlib.load(template)
    data = nbt['Data']
    if (data['DataVersion'] != 3955
            or data['WorldGenSettings']['dimensions']['minecraft:overworld']['generator']['type'] != 'minecraft:flat'):
        raise ValueError('Use a Minecraft Java 1.21.1 flat world level.dat as template')
    for key in nbt.keys() - {'Data'}:
        del nbt[key]
    for key in ('Player', 'forgeLifecycle', 'neoDayTimePerTick', 'neoDayTimeFraction',
                'LastPlayed', 'ScheduledEvents', 'CustomBossEvents', 'DragonFight'):
        data.pop(key, None)
    data.update(LevelName=String(WORLD), allowCommands=Byte(0), SpawnX=Int(0), SpawnY=Int(100),
                SpawnZ=Int(0), SpawnAngle=Float(0), GameType=Int(1), Difficulty=Byte(0), DayTime=Long(6000),
                Time=Long(0), WasModded=Byte(0), initialized=Byte(1), confirmedExperimentalSettings=Byte(1))
    data['ServerBrands'] = List[String]([String('vanilla')])
    gen = data['WorldGenSettings']
    dimensions = gen['dimensions']
    for key in dimensions.keys() - {'minecraft:overworld', 'minecraft:the_nether', 'minecraft:the_end'}:
        del dimensions[key]
    gen['generate_features'] = Byte(0)
    data['DataPacks'].update(Enabled=List[String]([String('vanilla')]), Disabled=List[String]([]))
    save = game / 'saves' / WORLD
    save.mkdir(parents=True)
    nbt.save(save / 'level.dat')


def case_result(case, rc, text):
    markers = re.findall(r'F14_RESULT case=[^\r\n<\]]*', text)
    protocol_pass = len(markers) == 1 and markers[0].startswith(f'F14_RESULT case={case} result=PASS ')
    return {'protocol_pass': protocol_pass, 'clean_exit': rc == 0, 'exit_code': rc}, markers


def run_case(case, temp, output, mods, options, template, expected_version):
    game = temp / case
    game.mkdir()
    for directory in ('mods', 'home', 'tmp', 'natives'):
        (game / directory).mkdir()
    for path in mods.values():
        shutil.copy2(path, game / 'mods' / path.name)
    seed_world(template, game)
    (game / 'options.txt').write_text('narrator:0\nonboardAccessibility:false\ntutorialStep:none\n'
                                     'soundCategory_master:0.0\nfullscreen:false\nrenderDistance:4\n'
                                     'simulationDistance:5\nguiScale:2\nmaxFps:30\nenableVsync:false\n')
    assets, asset_id, log_config, cp = options
    command = [
        'xvfb-run', '-a', '-n', '170', '-s', '-screen 0 960x540x24 -nolisten tcp',
        str(JAVA), '-Xmx2304m', '-XX:ActiveProcessorCount=2',
        f'-Duser.home={game}/home',
        f'-Djava.io.tmpdir={game}/tmp', f'-Dlog4j.configurationFile={assets}/log_configs/{log_config}',
        *[f'-D{k}={game}/natives' for k in ('jna.tmpdir', 'org.lwjgl.system.SharedLibraryExtractPath', 'io.netty.native.workdir')],
        f'-Dkc.f14.case={case}', f'-Dkc.f14.version={expected_version}', '-Dmixin.debug.countInjections=true',
        '-cp', ':'.join(map(str, cp)),
        'net.fabricmc.loader.impl.launch.knot.KnotClient',
        '--username', 'KC_F14', '--version', f'fabric-loader-{LOADER}-{MC}', '--gameDir', str(game),
        '--assetsDir', str(assets), '--assetIndex', asset_id, '--width', '960', '--height', '540',
        '--uuid', '4820d872a97b42358868be8435f32015', '--accessToken', '0', '--userType', 'legacy',
        '--quickPlaySingleplayer', WORLD,
    ]
    # No inherited launcher credentials, display, desktop session, or Java overrides.
    env = {'PATH': '/usr/bin:/bin', 'HOME': str(game / 'home'), 'TMPDIR': str(game / 'tmp'),
           'LIBGL_ALWAYS_SOFTWARE': '1', 'GALLIUM_DRIVER': 'llvmpipe', 'ALSOFT_DRIVERS': 'null', 'LANG': 'C.UTF-8'}
    log = output / f'{case.lower()}.log'
    print(f'{case}: starting fresh integrated client; log: {log}', flush=True)
    try:
        with log.open('w') as stream, subprocess.Popen(command, cwd=game, env=env, stdout=stream,
                stderr=subprocess.STDOUT, start_new_session=True) as proc:
            try:
                rc = proc.wait(timeout=150)
            except BaseException:
                os.killpg(proc.pid, signal.SIGTERM)
                try:
                    proc.wait(timeout=10)
                except subprocess.TimeoutExpired:
                    os.killpg(proc.pid, signal.SIGKILL)
                raise
    finally:
        for crash in (game / 'crash-reports').glob('*.txt'):
            shutil.copy2(crash, output / f'{case.lower()}-{crash.name}')
    result, markers = case_result(case, rc, log.read_text(errors='replace'))
    protocol = 'PASS' if result['protocol_pass'] else 'FAIL'
    print(f'{case}: protocol={protocol}; exit={rc}; {markers or "missing fixture result"}', flush=True)
    return result


def main():
    resource.setrlimit(resource.RLIMIT_CORE, (0, 0))
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ('profile', 'flat-level-dat', 'output', 'kc', 'modularui', 'configuration', 'fabric-api', 'peer'):
        parser.add_argument(f'--{name}', type=Path, required=True)
    parser.add_argument('--gradle-cache', type=Path, default=Path.home() / '.gradle/caches/modules-2/files-2.1')
    parser.add_argument('--expected-version', type=int, default=1, help='Expected K&C wire version (default: 1)')
    parser.add_argument('cases', nargs='*', metavar='CASE', help='Default: HELLO MISSING MISMATCH')
    args = parser.parse_args()
    cases = args.cases or CASES
    if len(set(cases)) != len(cases) or set(cases) - set(CASES):
        parser.error(f'Provide distinct cases from {CASES}')
    if not 1 <= args.expected_version < 2**31 - 1:
        parser.error('Expected version and mismatching version must fit positive signed 32-bit integers')
    mods = {key: getattr(args, key).resolve(strict=True) for key in ('kc', 'modularui', 'configuration', 'fabric_api', 'peer')}
    if len({p.name for p in mods.values()}) != len(mods):
        raise ValueError('Provide distinct mod filenames')
    output = args.output.resolve()
    output.mkdir(mode=0o700, parents=True, exist_ok=False)
    hashes = {key: sha256(path) for key, path in mods.items()}
    if hashes['fabric_api'] != PINS['fabric-api']['sha256'] or hashes['configuration'] not in {
            PINS[key]['sha256'] for key in ('configuration-maven', 'configuration-modrinth')}:
        raise ValueError('Fabric API or Configuration differs from its repository pin')
    if 'team-reborn-energy' in PINS:
        energy = cached_module(args.gradle_cache, 'teamreborn', 'energy', '4.1.0').resolve(strict=True)
        if sha256(energy) != PINS['team-reborn-energy']['sha256']:
            raise ValueError('Team Reborn Energy differs from its repository pin')
        mods['energy'] = energy
        hashes['energy'] = PINS['team-reborn-energy']['sha256']
    options = assets_and_classpath(args.profile.resolve(strict=True), args.gradle_cache.resolve(strict=True))
    template = args.flat_level_dat.resolve(strict=True)
    manifest = {'minecraft': MC, 'loader': LOADER, 'java': str(JAVA), 'cases': cases, 'expected_version': args.expected_version,
                'mods': {key: {'path': str(path), 'sha256': hashes[key]} for key, path in mods.items()},
                'classpath': {str(path): sha256(path) for path in options[3]}, 'template_sha256': sha256(template),
                'transport': 'private unpublished integrated server; Netty local object channel'}
    (output / 'inputs.json').write_text(json.dumps(manifest, indent=2) + '\n')
    with Path('/tmp/kc-jvm.lock').open() as lock, tempfile.TemporaryDirectory(prefix='kc-k16-f14-') as temp:
        fcntl.flock(lock, fcntl.LOCK_EX)
        results = [run_case(case, Path(temp), output, mods, options, template, args.expected_version) for case in cases]
    (output / 'verdict.json').write_text(json.dumps(dict(zip(cases, results)), indent=2) + '\n')
    if not all(result['protocol_pass'] for result in results):
        return 1
    return 0 if all(result['clean_exit'] for result in results) else 2


if __name__ == '__main__':
    def terminated(*_):
        raise SystemExit(143)

    signal.signal(signal.SIGTERM, terminated)
    raise SystemExit(main())
