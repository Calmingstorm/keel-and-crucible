#!/usr/bin/env python3
"""Provision, stage and verify the private F07 Fabric client. Never starts Java."""

import argparse
import fcntl
import hashlib
import json
import os
from pathlib import Path
import re
import shlex
import shutil
import stat
import subprocess
import tempfile
import zipfile

PROJECTS = Path('/home/odin/projects')
ROOT = PROJECTS / 'kc-f07-client'
GAME = ROOT / 'game'
F03 = PROJECTS / 'kc-f03-render'
PROFILE = F03 / 'client-fabric'
YAMC = F03 / 'tools/yamc.py'
PORT = 25707
MC = '1.21.1'
LOADER = 'fabric-loader-0.20.1-1.21.1'
KNOT = 'net.fabricmc.loader.impl.launch.knot.KnotClient'
WORLD = 'F07Fabric'
PACK = 'f07-reload'
API = 'fabric-api-0.116.19+1.21.1.jar'
BRIDGE = 'yamcmcp-fabric-0.10.1+1.21.1.jar'
BASE = {
    API: '45eaea339da225d036151f1781566fd57359679f565e4677e040e448617db86d',
    BRIDGE: 'fd31f2ea956ce11c3a44b6bda4c13001799ab1f4b6d83cb33d63ac42c3011cdd',
}
STAGED = {
    'f07-production.jar': 'gtceu',
    'f07-companion.jar': 'kc_f07_test',
    'f07-configuration.jar': 'configuration',
    'f07-modularui.jar': 'modularui',
    'f07-team-reborn-energy.jar': 'team_reborn_energy',
}
PINS = json.loads((Path(__file__).resolve().parents[1] / 'dependency-pins.json').read_text())
CONFIG_SHA256 = PINS['configuration-modrinth']['sha256']
ENERGY_SHA256 = PINS['team-reborn-energy']['sha256']
MANIFEST = '.f07-stage.json'
PACKS = ['vanilla', 'fabric', f'file/{PACK}']


def need(ok, message):
    if not ok:
        raise ValueError(message)


def private(path, kind=stat.S_ISREG):
    s = path.lstat()
    need(kind(s.st_mode) and s.st_uid == os.getuid() and not s.st_mode & 0o077,
         f'Not private or unexpected type: {path}')


def digest(path):
    with path.open('rb') as f:
        return hashlib.file_digest(f, 'sha256').hexdigest()


def source_copy(src, dst):
    need(src.resolve() == src and src.is_file(), f'Not a regular source file: {src}')
    dst.parent.mkdir(parents=True, exist_ok=True)
    with src.open('rb') as inp, dst.open('xb') as out:
        shutil.copyfileobj(inp, out)


def profile_files():
    # Read only the classpath from the already-offline F03 args, never forward a launch flag.
    source_args = shlex.split((PROFILE / 'client.args').read_text())
    need(source_args.count('-cp') == 1 and source_args.count(KNOT) == 1, 'Unexpected F03 argfile')
    cp = [Path(p).relative_to(PROFILE) for p in source_args[source_args.index('-cp') + 1].split(':')]
    need(len(cp) == len(set(cp)) == 65 and all(
        p.parts[0] in ('libraries', 'versions') and '..' not in p.parts and p.suffix == '.jar' for p in cp
    ), 'Unexpected F03 classpath')
    meta = Path(f'versions/{LOADER}/{LOADER}.json')
    base = Path(f'versions/{MC}/{MC}.json')
    loader = json.loads((PROFILE / meta).read_text())
    need((loader['mainClass'], loader['inheritsFrom']) == (KNOT, MC), 'Unexpected Fabric metadata')
    vanilla = json.loads((PROFILE / base).read_text())
    asset_id = vanilla['assetIndex']['id']
    log_id = vanilla['logging']['client']['file']['id']
    need(all(re.fullmatch(r'[A-Za-z0-9_.-]+', k) for k in (asset_id, log_id)), 'Unexpected asset metadata')
    index = Path(f'assets/indexes/{asset_id}.json')
    log_config = Path(f'assets/log_configs/{log_id}')
    return cp, (meta, base, index, log_config), asset_id


def argfile():
    cp, (_, _, _, log_config), asset_id = profile_files()
    args = [
        '-Xmx2304m', '-XX:ActiveProcessorCount=2', f'-Duser.home={GAME}/home',
        f'-Djava.io.tmpdir={GAME}/tmp', f'-Dlog4j.configurationFile={GAME / log_config}',
        *[f'-D{k}={GAME}/natives' for k in ('java.library.path', 'jna.tmpdir',
            'org.lwjgl.system.SharedLibraryExtractPath', 'io.netty.native.workdir')],
        '-Dminecraft.launcher.brand=offline-f07', '-Dminecraft.launcher.version=1.0',
        '-cp', ':'.join(str(GAME / rel) for rel in cp), '-DFabricMcEmu=net.minecraft.client.main.Main', KNOT,
        '--username', 'KC_F07', '--version', LOADER, '--gameDir', str(GAME),
        '--assetsDir', str(GAME / 'assets'), '--assetIndex', asset_id,
        '--uuid', '312196424a9e3a3f8fbbf63108d1df07', '--accessToken', '0',
        '--clientId', '', '--xuid', '', '--userType', 'legacy', '--versionType', 'release',
        '--width', '1280', '--height', '720', '--quickPlaySingleplayer', WORLD,
    ]
    need(not any(any(c in a for c in '\n\r"\\') for a in args), 'Unsafe argument')
    return ''.join(f'"{a}"\n' for a in args)


def seed_world(root):
    # Use the F03 flat-world recipe and its approved source metadata, not the used F03 save.
    from nbtlib import Byte, Float, Int, List, Long, String, load

    template = '/home/odin/reviews/pocket-industry/performance/task73/run-flat/world/level.dat'
    data = load(template)
    tag = data['Data']
    need(tag['DataVersion'] == 3955, 'Unexpected world data version')
    # Remove foreign loader state and dimension in addition to the F03 recipe.
    for key in set(data) - {'Data'}:
        del data[key]
    for key in ('Player', 'forgeLifecycle', 'neoDayTimePerTick', 'neoDayTimeFraction',
                'LastPlayed', 'ScheduledEvents', 'CustomBossEvents', 'DragonFight'):
        tag.pop(key, None)
    tag.update(LevelName=String(WORLD), allowCommands=Byte(1), SpawnX=Int(0), SpawnY=Int(100),
               SpawnZ=Int(-5), SpawnAngle=Float(0), GameType=Int(1), Difficulty=Byte(0), DayTime=Long(6000),
               Time=Long(0), WasModded=Byte(0), initialized=Byte(1), confirmedExperimentalSettings=Byte(1))
    tag['ServerBrands'] = List[String]([String('vanilla')])
    gen = tag['WorldGenSettings']
    dims = gen['dimensions']
    keep = {'minecraft:overworld', 'minecraft:the_nether', 'minecraft:the_end'}
    need(keep <= dims.keys() and dims['minecraft:overworld']['generator']['type'] == 'minecraft:flat',
         'Unexpected flat-world template')
    for key in set(dims) - keep:
        del dims[key]
    gen['generate_features'] = Byte(0)
    tag['GameRules'].update(doDaylightCycle=String('false'), doWeatherCycle=String('false'),
                            doMobSpawning=String('false'), spawnRadius=String('0'))
    tag['DataPacks']['Enabled'] = List[String]([String('vanilla')])
    tag['DataPacks']['Disabled'] = List[String]([])
    world = root / 'saves' / WORLD
    world.mkdir(parents=True)
    data.save(world / 'level.dat')


def yamc(root, *args):
    subprocess.run([str(YAMC), str(root), *map(str, args)], check=True)


def provision():
    ROOT.mkdir(exist_ok=True)
    private(ROOT, stat.S_ISDIR)
    # Claim provisioning without touching any existing profile. Publish only a complete tree.
    with (ROOT / '.provision.lock').open('a') as lock:
        fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
        need(not os.path.lexists(GAME), f'Already provisioned; refusing to overwrite {GAME}')
        with tempfile.TemporaryDirectory(prefix='.prep-', dir=ROOT) as tmp:
            root = Path(tmp) / 'game'
            root.mkdir()
            cp, meta_files, _ = profile_files()
            _, _, index, _ = meta_files
            hashes = {v['hash'] for v in json.loads((PROFILE / index).read_text())['objects'].values()}
            need(hashes and all(re.fullmatch('[0-9a-f]{40}', h) for h in hashes), 'Unexpected asset index')
            natives = [Path('natives') / f'lib{lib}.so' for lib in (
                'freetype', 'glfw', 'jemalloc', 'lwjgl_opengl', 'lwjgl', 'lwjgl_stb', 'lwjgl_tinyfd', 'openal')]
            for rel in (*cp, *meta_files, *natives, *(Path(f'assets/objects/{h[:2]}/{h}') for h in sorted(hashes))):
                source_copy(PROFILE / rel, root / rel)
            for sub in ('home', 'tmp', 'mods', 'logs', 'home/.config', 'home/.cache', 'home/.local/share'):
                (root / sub).mkdir(parents=True, exist_ok=True)
            source_copy(PROFILE / 'mods' / API, root / 'mods' / API)
            yamc(root, 'prep', 'fabric', PORT)
            verify_base(root)
            seed_world(root)
            (root / 'client.args').write_text(argfile())
            (root / '.f07.lock').touch(exist_ok=False)
            (root / 'options.txt').write_text(
                'narrator:0\nonboardAccessibility:false\ntutorialStep:none\nsoundCategory_master:0.0\n'
                'fullscreen:false\nfov:0.0\nrenderDistance:8\nsimulationDistance:5\nguiScale:2\n'
                'fovEffectScale:0.0\nrenderClouds:"false"\ngraphicsMode:1\nao:true\n'
                'pauseOnLostFocus:false\nbobView:false\nenableVsync:false\n'
                f'resourcePacks:{json.dumps(PACKS, separators=(",", ":"))}\n')
            pack = root / 'resourcepacks' / PACK
            pack.mkdir(parents=True)
            (pack / 'pack.mcmeta').write_text('{"pack":{"pack_format":34,"description":"F07 reload control"}}\n')
            root.rename(GAME)
    print(f'Provisioned {GAME}. Stage the F07 JARs and dependencies before launch.')


def verify_base(root):
    private(root / 'mods', stat.S_ISDIR)
    private(root / 'config', stat.S_ISDIR)
    for name, expected in BASE.items():
        path = root / 'mods' / name
        private(path)
        need(digest(path) == expected, f'Approved JAR hash mismatch: {name}')
    private(root / 'config/yamcmcp.properties')
    settings = json.loads((root / '.yamc-f03.json').read_text())
    need(settings['port'] == PORT and settings['loader'] == 'fabric', 'Wrong F07 YAMC instance')
    yamc(root, 'verify')


def verify_mods(require_staged):
    mods = GAME / 'mods'
    private(mods, stat.S_ISDIR)
    present = {p.name for p in mods.iterdir()}
    if not require_staged and present == BASE.keys():
        return
    need(present == BASE.keys() | STAGED.keys() | {MANIFEST},
         'Expected only Fabric API, YAMC and the five staged F07 JARs; missing or stale files in mods/')
    private(mods / MANIFEST)
    manifest = json.loads((mods / MANIFEST).read_text())
    need(manifest.keys() == BASE.keys() | STAGED.keys(), 'Unexpected staged hash manifest')
    for name, row in manifest.items():
        path = mods / name
        private(path)
        need(digest(path) == row['sha256'], f'Staged SHA-256 mismatch: {name}')
        if name in STAGED:
            need(row['mod_id'] == STAGED[name], f'Staged mod ID mismatch: {name}')
        if name == 'f07-configuration.jar':
            need(row['sha256'] == CONFIG_SHA256, 'Staged Configuration did not match the F06 install pin')


def verify(mode):
    private(ROOT, stat.S_ISDIR)
    private(GAME, stat.S_ISDIR)
    need(GAME == GAME.resolve(), 'Scratch game directory must be canonical')
    verify_base(GAME)
    verify_mods(mode == 'verify')
    private(GAME / 'client.args')
    need((GAME / 'client.args').read_text() == argfile(), 'Offline launch args changed')
    for d in ('home', 'tmp', 'saves', 'resourcepacks', 'logs'):
        private(GAME / d, stat.S_ISDIR)
    for p in ('options.txt', f'saves/{WORLD}/level.dat', f'resourcepacks/{PACK}/pack.mcmeta'):
        private(GAME / p)
    packs = [line.split(':', 1)[1] for line in (GAME / 'options.txt').read_text().splitlines()
             if line.startswith('resourcePacks:')]
    need(len(packs) == 1 and json.loads(packs[0]) == PACKS, 'F07 resource pack order changed')


def stage(paths):
    private(GAME, stat.S_ISDIR)
    private(GAME / '.f07.lock')
    with (GAME / '.f07.lock').open('r+') as lock:
        fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
        # Permit a clean restage after a previous packet used a different manifest schema.
        verify_base(GAME)
        mods = GAME / 'mods'
        with tempfile.TemporaryDirectory(prefix='.stage-', dir=ROOT) as tmp:
            new = Path(tmp) / 'new'
            old = Path(tmp) / 'old'
            manifest = {name: {'sha256': sha} for name, sha in BASE.items()}
            for name in BASE:
                source_copy(mods / name, new / name)
            for path, name in zip(paths, STAGED, strict=True):
                path = path.resolve(strict=True)
                need(path.suffix == '.jar' and not path.is_relative_to(GAME), 'Pass external .jar inputs')
                target = new / name
                source_copy(path, target)
                with zipfile.ZipFile(target) as jar:
                    need(jar.testzip() is None, f'Corrupt JAR: {path.name}')
                    info = json.loads(jar.read('fabric.mod.json'))
                modid = info['id']
                need(modid == STAGED[name], f'Unexpected Fabric mod id for {name}: {modid}')
                sha = digest(target)
                if name == 'f07-configuration.jar':
                    need(sha == CONFIG_SHA256, 'Configuration did not match the F06 install pin')
                if name == 'f07-team-reborn-energy.jar':
                    need(sha == ENERGY_SHA256, 'Energy did not match the F10 install pin')
                manifest[name] = {'sha256': sha, 'source': path.name, 'mod_id': modid}
            (new / MANIFEST).write_text(json.dumps(manifest, indent=2, sort_keys=True) + '\n')
            mods.rename(old)
            try:
                new.rename(mods)
            except BaseException:
                old.rename(mods)
                raise
        verify_mods(True)
    for name in STAGED:
        print(f'{manifest[name]["sha256"]}  {mods / name}')


def main():
    os.umask(0o077)
    p = argparse.ArgumentParser(description=__doc__)
    commands = p.add_subparsers(dest='command', required=True)
    for name in ('provision', 'verify-prepared', 'verify'):
        commands.add_parser(name)
    jars = commands.add_parser('stage', help='install approved F07 input JARs and record their hashes')
    jars.add_argument('production', type=Path)
    jars.add_argument('companion', type=Path)
    jars.add_argument('configuration', type=Path)
    jars.add_argument('modularui', type=Path)
    jars.add_argument('energy', type=Path)
    args = p.parse_args()
    try:
        if args.command == 'provision':
            provision()
        elif args.command == 'stage':
            stage((args.production, args.companion, args.configuration, args.modularui, args.energy))
        else:
            verify(args.command)
            print(f'{GAME}: {args.command} passed')
    except BlockingIOError:
        p.exit(1, 'F07 provisioning or launch lock is busy\n')
    except (OSError, ValueError, KeyError, TypeError, zipfile.BadZipFile, subprocess.CalledProcessError) as exc:
        p.exit(1, f'F07 preparation refused: {exc}\n')


if __name__ == '__main__':
    main()
