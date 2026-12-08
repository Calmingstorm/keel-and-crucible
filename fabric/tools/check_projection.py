#!/usr/bin/env python3
"""Exercise the in-repo projector and independently audit its output trees (no JVM)."""

import argparse
import hashlib
import json
import os
import subprocess
import sys
import tempfile
from pathlib import Path

sys.dont_write_bytecode = True
from project import BUILD, FABRIC, REPO, Reject, derive

BASE = FABRIC / 'profiles/baseline.json'
ENGINE = FABRIC / 'tools/project.py'
JAVA = 'src/main/java/com/gregtechceu/gtceu/'
BLOCK = JAVA + 'api/block/property/GTBlockStateProperties.java'
CONFIG = JAVA + 'config/ConfigHolder.java'
BLOOM = JAVA + 'client/bloom/BloomType.java'
REGISTRY_RUNTIME = {JAVA + path for path in (
    'api/data/chemical/Element.java',
    'api/data/chemical/material/info/MaterialIconSet.java',
    'common/data/GTElements.java',
    'common/data/GTParticleTypes.java',
    'common/data/GTValueProviderTypes.java',
    'common/data/loot/GTLootConditions.java',
    'common/item/armor/GTArmorMaterials.java',
    'common/loot/condition/GTConfigValueCondition.java',
    'common/particle/HazardParticleOptions.java',
    'common/valueprovider/AddedFloat.java',
    'common/valueprovider/CastedFloat.java',
    'common/valueprovider/FlooredInt.java',
    'common/valueprovider/MultipliedFloat.java',
)}
TANK = JAVA + 'api/transfer/fluid/CustomFluidTank.java'
FLUID = JAVA + 'api/capability/recipe/FluidRecipeCapability.java'
LATHE = JAVA + 'common/machine/trait/LatheRecipeLogic.java'
JADE = JAVA + 'integration/jade/provider/GTFluidStorageProvider.java'
LOCALE = 'src/main/resources/assets/gtceu/lang/zh_cn.json'


def require(condition, message):
    if not condition:
        raise AssertionError(message)


def git(repo, *args, data=None):
    return subprocess.check_output(['git', '--no-replace-objects', '-C', str(repo), *args], input=data)


def blob(repo, pin, path):
    return git(repo, 'cat-file', 'blob', f'{pin}:{path}')


def sha(data):
    return hashlib.sha256(data).hexdigest()


def snapshot(path):
    return {p.relative_to(path).as_posix(): p.read_bytes() for p in path.rglob('*') if p.is_file()}


def run(repo, out, profile=BASE, *options, diagnostic=None, seed='1'):
    command = [sys.executable, str(ENGINE), '--repo', str(repo), '--profile', str(profile), '--out', str(out), *options]
    proc = subprocess.run(command, capture_output=True, text=True,
                          env=os.environ | {'PYTHONHASHSEED': seed,
                                            'TZ': 'UTC' if seed == '1' else 'Pacific/Honolulu'})
    if diagnostic:
        require(proc.returncode == 2 and diagnostic in proc.stderr,
                f'expected {diagnostic}, got {proc.returncode}: {proc.stdout}{proc.stderr}')
        print(f'rejected: {diagnostic}', flush=True)
    else:
        require(proc.returncode == 0, f'{command}: {proc.stderr}')
    return proc.stdout


def clone(source, dest, pin, entries):
    # Only selected paths need to exist in this independent checkout. Unrelated
    # paths may be unpopulated, which also tests that the guard is scope-limited.
    git(source, 'clone', '--quiet', '--shared', '--no-checkout', '--', str(source), str(dest))
    git(dest, 'update-ref', '--no-deref', 'HEAD', pin)
    git(dest, 'read-tree', pin)
    git(dest, 'checkout-index', '-z', '--stdin', data=b''.join(p.encode() + b'\0' for p in entries))


def audit(repo, profile_path, out):
    raw_profile = profile_path.read_bytes()
    profile = json.loads(raw_profile)
    pin = profile['native_commit']
    expected = profile['entries']
    files = snapshot(out)
    ledger = json.loads(files.pop('ledger.json'))
    require(ledger['schema'] == 1 and ledger['commit'] == pin and ledger['baseline'] == profile['baseline'],
            'ledger schema or Git provenance')
    require(ledger['profile_sha256'] == sha(raw_profile) and ledger['projector_sha256'] == sha(ENGINE.read_bytes()),
            'profile and projector digests')
    require([row['source'] for row in ledger['entries']] == sorted(expected), 'complete sorted entry inventory')
    for row in ledger['entries']:
        source = row['source']
        entry = expected[source]
        raw = blob(repo, pin, source)
        require(row['source_sha256'] == sha(raw) and row['mode'] == entry['kind'], f'input digest and mode: {source}')
        rules = [entry['id']] if 'id' in entry else [x['id'] for x in entry.get('required_imports', []) + entry['rules']]
        require(row['rules'] == rules, f'rule ids: {source}')
        require(row.get('output') == entry.get('output'), f'output path: {source}')
        if 'output' not in entry:
            require(row['mode'] == 'review-only' and 'output_sha256' not in row, f'omission: {source}')
            continue
        actual = files.pop(entry['output'])
        require(row['output_sha256'] == sha(actual), f'output digest: {source}')
        if row['mode'] == 'override':
            require(row['owned'] == entry['owned'] and row['owned_sha256'] == entry['owned_sha256'] == sha(actual),
                    f'owned provenance: {source}')
            require(actual == (FABRIC / row['owned']).read_bytes(), f'owned bytes: {source}')
        if source == LOCALE:
            require(actual == raw, 'locale must copy the reviewed blob byte for byte')
        if source == BLOCK:
            header, body = actual.split(b'\n', 1)
            require(BLOCK.encode() in header and b'LGPL-3.0' in header and body == raw,
                    'runtime Java must add only a provenance comment to the reviewed blob')
    require(not files, f'unexpected output paths: {list(files)}')
    print(f'audited {len(expected)} native inputs and all generated output digests and rules', flush=True)


def rule_controls(repo, pin, entries):
    def rejects(source, text, diagnostic):
        try:
            derive(source, text.encode(), entries[source])
        except Reject as exc:
            require(diagnostic in str(exc), f'expected {diagnostic}, got {exc}')
        else:
            raise AssertionError(f'expected rejection: {diagnostic}')

    tank = blob(repo, pin, TANK).decode()
    imp = 'import net.neoforged.neoforge.fluids.FluidStack;'
    rejects(TANK, tank.replace(imp, imp + '\nimport net.neoforged.neoforge.items.IItemHandler;'), 'UNKNOWN_LOADER_IMPORT')
    storage = '    public CustomFluidTank(int capacity) {'
    rejects(TANK, tank.replace(storage, '    private net.neoforged.neoforge.items.IItemHandler unknown;\n' + storage),
            'UNCLASSIFIED_LOADER_REFERENCE')
    marker = 'public class CustomFluidTank'
    rejects(TANK, tank.replace(marker, '@SuppressWarnings("net.neoforged.neoforge.items.IItemHandler")\n' + marker),
            'UNCLASSIFIED_LOADER_REFERENCE')
    rejects(TANK, tank.replace(imp, ''), 'ANCHOR_COUNT: tank.import.FluidStack: expected 1, got 0')
    rejects(TANK, tank.replace(imp, imp + '\n' + imp), 'ANCHOR_COUNT: tank.import.FluidStack: expected 1, got 2')
    rejects(JADE, blob(repo, pin, JADE).decode() + '\n', 'TOUCHED_OVERRIDE')
    rejects(LATHE, blob(repo, pin, LATHE).decode() + '\n', 'UNREVIEWED_OUTSIDE_SLICE')
    rejects(LOCALE, '{"numeric": 17}', 'RESOURCE_SHAPE')
    rejects(LOCALE, '{"duplicate": "a", "duplicate": "b"}', 'DUPLICATE_JSON_KEY')
    for path in (CONFIG, BLOOM, *sorted(REGISTRY_RUNTIME)):
        rejects(path, blob(repo, pin, path).decode() + '\n', 'TOUCHED_PINNED_SOURCE')
    print('F04 rule controls: loader, missing and ambiguous anchors, overrides, omissions and JSON', flush=True)


def baseline_checks(tmp):
    profile = json.loads(BASE.read_bytes())
    pin, entries = profile['native_commit'], profile['entries']
    alternate = tmp / 'independent-checkout'
    clone(REPO, alternate, pin, entries)
    a, b = tmp / 'base-a', tmp / 'base-b'
    run(REPO, a)
    run(alternate, b, seed='73')
    baseline = snapshot(a)
    require(baseline == snapshot(b), 'different output across checkout paths, hash seeds and time zones')
    require({p for p in baseline if not p.startswith('fixtureJava/')}
            == {*(entries[p]['output'] for p in {BLOCK, LOCALE, CONFIG, BLOOM} | REGISTRY_RUNTIME), 'ledger.json'},
            'runtime projection escaped reviewed scope')
    require(len(entries) == 14 + len(REGISTRY_RUNTIME) and len(baseline) == 10 + len(REGISTRY_RUNTIME),
            'reviewed input or output inventory changed')
    audit(REPO, BASE, a)
    print('deterministic output across two checkouts, hash seeds and time zones', flush=True)

    unrelated = alternate / 'fabric' / 'dev-edit.txt'
    unrelated.parent.mkdir(exist_ok=True)
    unrelated.write_text('staged Fabric content\n')
    git(alternate, 'add', '-f', '--', 'fabric/dev-edit.txt')
    unrelated.write_text('unstaged Fabric content\n')
    output = b / entries[BLOCK]['output']
    os.utime(output, (1000000000, 1000000000))
    mtime = output.stat().st_mtime_ns
    require('unchanged' in run(alternate, b) and output.stat().st_mtime_ns == mtime,
            'unrelated Fabric changes should neither reject nor rewrite output')
    run(alternate, b, BASE, '--check')

    source = alternate / BLOCK
    raw = source.read_bytes()
    source.write_bytes(raw + b'\n')
    run(alternate, b, diagnostic='CHECKOUT_WORKTREE_DRIFT')
    git(alternate, 'add', '--', BLOCK)
    source.write_bytes(raw)
    run(alternate, b, diagnostic='CHECKOUT_INDEX_DRIFT')
    git(alternate, 'restore', '--staged', '--source', pin, '--', BLOCK)
    source.unlink()
    run(alternate, b, diagnostic='CHECKOUT_WORKTREE_DRIFT: MISSING_OR_NONREGULAR_FILE')
    source.symlink_to(REPO / BLOCK)
    run(alternate, b, diagnostic='CHECKOUT_WORKTREE_DRIFT: MISSING_OR_NONREGULAR_FILE')
    source.unlink()
    source.write_bytes(raw)
    source.chmod(0o755)
    run(alternate, b, diagnostic='CHECKOUT_WORKTREE_DRIFT: MISSING_OR_NONREGULAR_FILE')
    source.chmod(0o644)
    run(alternate, b, BASE, '--commit', 'HEAD', diagnostic='PROFILE_PIN_MISMATCH')
    require(snapshot(b) == baseline, 'failed native checks must not overwrite previous good output')

    extra = b / 'undeclared.txt'
    extra.write_bytes(b'accidentally added output\n')
    run(alternate, b, BASE, '--check', diagnostic='OUTPUT_DRIFT')
    require(extra.is_file(), '--check must not change output')
    run(alternate, b)
    require(snapshot(b) == baseline, 'generation must repair projection drift and remove undeclared outputs')

    edited_profile = tmp / 'edited.json'
    entries[LATHE]['output'] = entries[FLUID]['output']
    edited_profile.write_text(json.dumps(profile))
    run(alternate, b, edited_profile, diagnostic='OUTPUT_COLLISION')
    entries[LATHE]['output'] = 'fixtureJava/net/calmingstorm/kcproof/replay/LatheRecipeLogic.java'
    entries[JADE]['owned_sha256'] = '0' * 64
    edited_profile.write_text(json.dumps(profile))
    run(alternate, b, edited_profile, diagnostic='TOUCHED_OWNED_FILE')
    require(snapshot(b) == baseline, 'failed rule checks must not overwrite previous good output')
    rule_controls(REPO, pin, entries)
    return baseline


def replay_checks(tmp, replay_repo, baseline):
    def changed(before, after):
        return {p for p in before.keys() | after.keys() if p != 'ledger.json' and before.get(p) != after.get(p)}

    prev = baseline
    first_clone = None
    for label, changes in [('fluid-prereq', {LATHE, FLUID}), ('fluid', {FLUID}), ('replay', {JADE, LOCALE})]:
        path = FABRIC / 'profiles' / f'{label}.json'
        profile = json.loads(path.read_bytes())
        dest, out = tmp / f'{label}-checkout', tmp / label
        clone(replay_repo, dest, profile['native_commit'], profile['entries'])
        run(dest, out, path, seed='73')
        audit(dest, path, out)
        current = snapshot(out)
        expected = {profile['entries'][src]['output'] for src in changes}
        require(changed(prev, current) == expected, f'{label}: changed more or fewer outputs than reviewed')
        prev = current
        if first_clone is None:
            first_clone = dest

    # HEAD must agree too, even if the selected worktree bytes and index are restored to baseline.
    base = json.loads(BASE.read_bytes())
    git(first_clone, 'restore', '--source', base['native_commit'], '--staged', '--worktree', '--', *base['entries'])
    run(first_clone, tmp / 'not-published', diagnostic='CHECKOUT_HEAD_DRIFT')
    require(not (tmp / 'not-published').exists(), 'failed HEAD check published output')

    # All paths changed between reviewed ancestry and the replay pin must be classified, even omissions.
    profile = json.loads((FABRIC / 'profiles/replay.json').read_bytes())
    profile['entries'].pop(JAVA + 'api/capability/recipe/ItemRecipeCapability.java')
    missing_review = tmp / 'missing-review.json'
    missing_review.write_text(json.dumps(profile))
    run(dest, out, missing_review, diagnostic='UNCLASSIFIED_DELTA')
    print('all three retained F04 replay stages match reviewed output scopes', flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--replay-repo', type=Path, help='optional scratch repo containing the F04 replay commits')
    args = parser.parse_args()
    BUILD.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix='projection-tests-', dir=BUILD) as scratch:
        tmp = Path(scratch)
        baseline = baseline_checks(tmp)
        if args.replay_repo is not None:
            replay_checks(tmp, args.replay_repo.resolve(), baseline)
    print('projection checks passed', flush=True)


if __name__ == '__main__':
    main()
