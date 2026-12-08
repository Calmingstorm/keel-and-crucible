#!/usr/bin/env python3
"""Project the canonical GameTest registration and fixture paths into the dev-only mod."""

import argparse
import json
import re
import shutil
from dataclasses import astuple, dataclass, replace
from pathlib import Path


PACKAGE = 'com.gregtechceu.gtceu.fabric.gametest'
ENTRYPOINT = PACKAGE + '.GeneratedGameTests'
DISCOVERY = PACKAGE + '.GameTestDiscovery'
SNAPSHOT = PACKAGE + '.GeneratedRecipeSnapshot'
TOKEN = re.compile(r'"""(?:\\.|(?!""")[\s\S])*"""|"(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])*\'|'
                   r'//[^\n]*|/\*[\s\S]*?\*/')
NAME = r'[A-Za-z_][A-Za-z0-9_]*'
REGISTRATION = re.compile(r'@(GameTest|BeforeBatch|AfterBatch|GameTestGenerator)\b')
ARGS = re.compile(r'\(\s*((?:[^()"\']|"(?:\\.|[^"\\])*")*?)\s*\)', re.S)
METHOD = re.compile(r'\s*public\s+(?:(static)\s+)?void\s+(' + NAME +
                    r')\s*\(\s*(' + NAME + r')\s+' + NAME + r'\s*\)\s*\{')
INTEGER = r'[0-9]+[lL]?(?:\s*\+\s*[0-9]+[lL]?)*'
ARG = re.compile(r'\s*(' + NAME + r')\s*=\s*("(?:\\.|[^"\\])*"|true|false|' + INTEGER + r')\s*(,|$)')
HOLDER = re.compile(r'(?m)^@GameTestHolder\(GTCEu\.MOD_ID\)\s*$')
PREFIX = re.compile(r'(?m)^@PrefixGameTestTemplate\(false\)\s*$')
NON_VANILLA = (
    'net.neoforged.neoforge.gametest.GameTestHolder',
    'net.neoforged.neoforge.gametest.PrefixGameTestTemplate',
    'net.neoforged.testframework.annotation.ForEachTest',
    'net.neoforged.testframework.annotation.TestHolder',
    'net.neoforged.testframework.gametest.EmptyTemplate',
)
DECORATION = re.compile(r'(?m)^[ \t]*@(GameTestHolder|PrefixGameTestTemplate|TestHolder|ForEachTest|EmptyTemplate)\b')
ROTATIONS = ('NONE', 'CLOCKWISE_90', 'CLOCKWISE_180', 'COUNTERCLOCKWISE_90')


@dataclass(frozen=True)
class Test:
    name: str
    required: bool = True
    template: str = ''
    batch: str = 'defaultBatch'
    timeout: int = 100
    setup: int = 0
    rotation: str = 'NONE'
    manual: bool = False
    attempts: int = 1
    successes: int = 1
    sky: bool = False

    def row(self):
        return tuple(str(value).lower() if isinstance(value, bool) else str(value) for value in astuple(self))


def erase(text):
    return ''.join('\n' if c == '\n' else ' ' for c in text)


def mask(text, *, strings=False):
    return TOKEN.sub(lambda m: erase(m[0]) if strings or m[0].startswith('/') else m[0], text)


def snake(name):
    # FormattingUtil.toLowerCaseUnderscore (the native GameTestRegistry mixin).
    result = ''
    for left, right in zip(name, name[1:]):
        result += left.lower()
        if '_' not in (left, right) and not (left.isupper() and right.isupper()):
            if right.isupper() or (left.isdigit() != right.isdigit()):
                result += '_'
    return result + name[-1].lower()


def arguments(text):
    values = {}
    while text.strip():
        match = ARG.match(text)
        if not match:
            raise ValueError(f'unsupported annotation arguments: {text!r}')
        key, value, _ = match.groups()
        if key in values:
            raise ValueError(f'duplicate annotation argument: {key}')
        values[key] = (sum(int(term.strip().rstrip('lL')) for term in value.split('+'))
                       if value[0].isdigit() else json.loads(value))
        text = text[match.end():]
    return values


def test_spec(name, args):
    fields = dict(timeoutTicks='timeout', setupTicks='setup', attempts='attempts', requiredSuccesses='successes',
                  manualOnly='manual', required='required', skyAccess='sky', batch='batch')
    defaults = Test(name)
    template = args.pop('template', None)
    if not isinstance(template, str) or not re.fullmatch(r'[a-z0-9_/]+', template):
        raise ValueError(f'{name}: expected an explicit GT fixture path, got {template!r}')
    namespace = args.pop('templateNamespace', 'gtceu') or 'gtceu'
    if namespace != 'gtceu':
        raise ValueError(f'{name}: unsupported native test namespace {namespace!r}')
    steps = args.pop('rotationSteps', 0)
    if type(steps) is not int or not 0 <= steps < len(ROTATIONS):
        raise ValueError(f'{name}: invalid rotation {steps!r}')
    result = {'template': f'{namespace}:{template}', 'rotation': ROTATIONS[steps]}
    for key, value in args.items():
        if key not in fields or type(value) is not type(getattr(defaults, fields[key])):
            raise ValueError(f'{name}: unsupported/wrongly typed GameTest argument {key}={value!r}')
        result[fields[key]] = value
    spec = replace(defaults, **result)
    if spec.manual or not re.fullmatch(r'[A-Za-z0-9_]+', spec.batch):
        raise ValueError(f'{name}: manual tests or unusual batch names need an explicit policy')
    return spec


def parse(text, path, *, canonical):
    code, masked = mask(text), mask(text, strings=True)
    regs = list(REGISTRATION.finditer(masked))
    holder = bool(HOLDER.search(masked))
    if canonical and regs and (not holder or not PREFIX.search(masked)):
        raise ValueError(f'{path}: unsupported holder/prefix convention')
    if not regs:
        return [], [], holder
    pkg = re.search(r'(?m)^package ([\w.]+);', masked)
    cls = re.search(r'(?m)^public (?:final )?class (' + NAME + r')\b', masked)
    if pkg is None or cls is None:
        raise ValueError(f'{path}: expected a public test class')
    fqcn = f'{pkg[1]}.{cls[1]}'
    tests, hooks = [], []
    for mark in regs:
        ann = mark[1]
        args = ARGS.match(code, mark.end())
        if ann == 'GameTestGenerator' or not args:
            raise ValueError(f'{path}: unsupported @{ann} registration')
        attrs = arguments(args[1])
        cursor = args.end()
        # These decorations were never used by the native vanilla runner.
        while decoration := re.match(r'\s*@(TestHolder|EmptyTemplate)\b', masked[cursor:]):
            cursor += decoration.end()
            if attrs_match := ARGS.match(code, cursor):
                cursor = attrs_match.end()
        method = METHOD.match(masked, cursor)
        if not method:
            raise ValueError(f'{path}: cannot bind @{ann} at line {text.count(chr(10), 0, mark.start()) + 1}')
        static, name, parameter = method.groups()
        call = f'{fqcn}.{name}' if static else f'new {fqcn}().{name}'
        if ann == 'GameTest' and parameter == 'GameTestHelper':
            tests.append((test_spec(snake(name), attrs), call))
        elif ann in ('BeforeBatch', 'AfterBatch') and attrs.keys() == {'batch'} and static and parameter in ('ServerLevel', 'Level'):
            batch = attrs['batch']
            if not isinstance(batch, str) or not re.fullmatch(r'[A-Za-z0-9_]+', batch):
                raise ValueError(f'{path}: invalid batch {batch!r}')
            hooks.append((ann, batch, call))
        else:
            raise ValueError(f'{path}: unsupported @{ann} method {name}')
    return tests, hooks, holder


def project_body(text, path):
    masked, code = mask(text, strings=True), mask(text)
    ranges = []
    for marker in DECORATION.finditer(masked):
        attrs = ARGS.match(code, marker.end())
        ranges.append((marker.start(), attrs.end() if attrs else marker.end()))
    for marker in REGISTRATION.finditer(masked):
        attrs = ARGS.match(code, marker.end())
        if attrs is None:
            raise ValueError(f'{path}: unsupported vanilla registration')
        ranges.append((marker.start(), attrs.end()))
    for start, end in sorted(ranges, reverse=True):
        text = text[:start] + erase(text[start:end]) + text[end:]
    for fqcn in NON_VANILLA + tuple(f'net.minecraft.gametest.framework.{name}' for name in
                                   ('GameTest', 'BeforeBatch', 'AfterBatch')):
        text = text.replace(f'import {fqcn};\n', '')
    if path.name == 'RecipeSnapshot.java':
        text = replace_exact(text, path, (
            ('import net.neoforged.bus.api.SubscribeEvent;\n', ''),
            ('import net.neoforged.fml.common.EventBusSubscriber;\n', ''),
            ('import net.neoforged.neoforge.event.server.ServerStartedEvent;', 'import net.minecraft.server.MinecraftServer;'),
            ('@EventBusSubscriber(modid = GTCEu.MOD_ID)\n', ''),
            ('    @SubscribeEvent\n', ''),
            ('onServerStarted(ServerStartedEvent event)', 'onServerStarted(MinecraftServer minecraftServer)'),
            ('event.getServer() instanceof GameTestServer', 'minecraftServer instanceof GameTestServer'),
        ))
    if path.name == 'TestUtils.java':
        start = '    public static ServerPlayer makeMockSurvivalServerPlayer(GameTestHelper helper) {\n'
        body = re.search(re.escape(start) + r'(?s:.*?)\n    }(?=\n)', text)
        if not body or 'new FakeServerGamePacketListenerImpl(server, player)' not in body[0]:
            raise ValueError(f'{path}: native survival player construction changed')
        text = replace_exact(text, path, (
            (body[0], start + '        return GameTestPlayers.makeMockSurvivalServerPlayer(helper);\n    }'),
            ('import com.gregtechceu.gtceu.utils.fakeplayer.FakeServerGamePacketListenerImpl;',
             f'import {PACKAGE}.GameTestPlayers;'),
            ('import net.minecraft.server.MinecraftServer;\n', ''),
            ('import net.minecraft.server.level.ClientInformation;\n', ''),
            ('import net.minecraft.world.level.GameType;\n', ''),
            ('import com.mojang.authlib.GameProfile;\n', ''),
            ('import java.util.UUID;\n', ''),
            ("// don't tick part entities, like vanilla\n        ", ''),
            (' && !(entity instanceof net.neoforged.neoforge.entity.PartEntity)', ''),
        ))
    return text


def replace_exact(text, path, changes):
    for old, new in changes:
        if text.count(old) != 1:
            raise ValueError(f'{path}: test-only service seam changed: {old!r}')
        text = text.replace(old, new)
    return text


def render(tests, hooks):
    result = [f'package {PACKAGE};', '',
              'import net.minecraft.gametest.framework.*;', 'import net.minecraft.server.level.ServerLevel;',
              'import net.minecraft.world.level.block.Rotation;', 'import java.util.List;', '',
              'public final class GeneratedGameTests {', '    @GameTestGenerator',
              '    public List<TestFunction> generate() {', '        return List.of(']
    constructors = []
    for test, call in tests:
        n, r, structure, batch, timeout, setup, rotation, manual, attempts, successes, sky = test.row()
        constructors.append(f'            new TestFunction("{batch}", "{n}", "{structure}", Rotation.{rotation}, '
                            f'{timeout}, {setup}L, {r}, {manual}, {attempts}, {successes}, {sky}, '
                            f'helper -> {call}(helper))')
    result.extend([',\n'.join(constructors), '        );', '    }'])
    for i, (annotation, batch, call) in enumerate(hooks):
        result.extend(['', f'    @{annotation}(batch = "{batch}")',
                       f'    public static void batch{i}(ServerLevel level) {{', f'        {call}(level);', '    }'])
    return '\n'.join(result + ['}', ''])


def manifest(tests):
    return ''.join('\t'.join(spec.row()) + '\n' for spec, _ in tests)


def project(java, fixtures, pilot, base_metadata, baseline, out, canonical):
    tests, hooks, sources = [], [], {}
    for path in sorted(java.rglob('*.java')):
        text = path.read_text(encoding='utf-8')
        cases, batches, holder = parse(text, path, canonical=True)
        tests.extend(cases)
        hooks.extend(batches)
        if canonical and (not holder or cases or batches):
            sources[path.relative_to(java)] = project_body(text, path)
    tests.sort(key=lambda case: case[0].name)
    validate_inventory(tests, hooks, fixtures)
    actual, baseline_text = manifest(tests), baseline.read_text(encoding='utf-8')
    if actual != baseline_text:
        expected = set(baseline_text.splitlines())
        observed = set(actual.splitlines())
        raise ValueError(f'native baseline differs: missing/changed {sorted(expected - observed)}; '
                         f'new/changed {sorted(observed - expected)}')
    if not canonical:
        text = pilot.read_text(encoding='utf-8')
        tests, hooks, _ = parse(text, pilot, canonical=False)
        tests.sort(key=lambda case: case[0].name)
        validate_inventory(tests, hooks, fixtures)
        sources[Path(*PACKAGE.split('.')) / pilot.name] = project_body(text, pilot)
    metadata = json.loads(base_metadata.read_text(encoding='utf-8'))
    entrypoints = metadata['entrypoints']
    entrypoints['fabric-gametest'].append(ENTRYPOINT)
    entrypoints.setdefault('main', []).append(DISCOVERY)
    if canonical:
        entrypoints['main'].append(SNAPSHOT)
        sources[Path(*PACKAGE.split('.')) / 'GeneratedRecipeSnapshot.java'] = f'''package {PACKAGE};

import com.gregtechceu.gtceu.data.recipe.RecipeSnapshot;
import net.fabricmc.api.ModInitializer;

public final class GeneratedRecipeSnapshot implements ModInitializer {{
    @Override
    public void onInitialize() {{
        RecipeSnapshotLifecycle.register(RecipeSnapshot::onServerStarted);
    }}
}}
'''
    sources[Path(*PACKAGE.split('.')) / 'GeneratedGameTests.java'] = render(tests, sorted(hooks))
    if out.exists():
        shutil.rmtree(out)
    for path, content in sources.items():
        dest = out / 'java' / path
        dest.parent.mkdir(parents=True, exist_ok=True)
        dest.write_text(content, encoding='utf-8')
    dest = out / 'resources'
    shutil.copytree(fixtures, dest)
    (dest / 'fabric.mod.json').write_text(json.dumps(metadata, indent=2) + '\n', encoding='utf-8')
    (out / 'expected.tsv').write_text(manifest(tests), encoding='utf-8')
    print(f'Native baseline matched ({len(actual.splitlines())} annotations); generated {len(tests)} '
          f'{"canonical" if canonical else "harness-pilot"} registrations and {len(hooks)} batch hooks')


def validate_inventory(tests, hooks, fixtures):
    names = [case[0].name for case in tests]
    if not names or len(set(names)) != len(names):
        raise ValueError('empty or duplicate GameTest IDs')
    if len({(kind, batch) for kind, batch, _ in hooks}) != len(hooks):
        raise ValueError('duplicate batch hooks')
    for test, _ in tests:
        namespace, path = test.template.split(':')
        if not (fixtures / 'data' / namespace / 'structure' / f'{path}.nbt').is_file():
            raise ValueError(f'{test.name}: missing fixture {test.template}')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    for param in ('java', 'fixtures', 'pilot', 'metadata', 'baseline', 'out'):
        parser.add_argument(f'--{param}', type=Path, required=True)
    parser.add_argument('--canonical', action='store_true')
    args = parser.parse_args()
    try:
        project(args.java, args.fixtures, args.pilot, args.metadata, args.baseline, args.out, args.canonical)
    except (OSError, ValueError, KeyError) as exc:
        parser.exit(1, f'GameTest projection failed: {exc}\n')
