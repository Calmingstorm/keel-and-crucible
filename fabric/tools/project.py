#!/usr/bin/env python3
"""Project a reviewed native Git snapshot into the in-repo Fabric build (F04/F05)."""

import argparse
import hashlib
import json
import re
import stat
import subprocess
import sys
import tempfile
from pathlib import Path, PurePosixPath

import project_fluid_storage

FABRIC = Path(__file__).resolve().parents[1]
REPO = FABRIC.parent
BUILD = FABRIC / 'build'
REGULAR_BLOB = b'100644 blob'
LOADER = re.compile(r"\bnet\s*\.\s*(?:neoforged|minecraftforge)\b")
TOKEN = re.compile(
    r'/\*[\s\S]*?\*/|//[^\r\n]*|"""(?:\\[\s\S]|(?!""")[\s\S])*"""'
    r'|"(?:\\[^\r\n]|[^"\\\r\n])*"|\'(?:\\[^\r\n]|[^\'\\\r\n])*\''
    r'|\s+|[\w$]+|[^\s]'
)


class Reject(Exception):
    pass


def sha(data):
    return hashlib.sha256(data).hexdigest()


def git(repo, *args):
    result = subprocess.run(['git', '--no-replace-objects', '--literal-pathspecs', '-C', repo, *args],
                            capture_output=True)
    if result.returncode:
        raise Reject(f'GIT_INPUT: {result.stderr.decode(errors="replace").strip()}')
    return result.stdout


def tokens(text):
    # Unicode escapes are substituted before Java lexing; never guess their effect.
    if re.search(r'\\u+[0-9a-fA-F]{4}', text):
        raise Reject('UNSUPPORTED_JAVA: Unicode escape')
    items = []
    for m in TOKEN.finditer(text):
        value = m.group()
        if value.isspace() or value.startswith(('//', '/*')):
            continue
        if value in ('"', "'") or (value == '/' and text.startswith('/*', m.start())):
            raise Reject('UNSUPPORTED_JAVA: unterminated literal or comment')
        items.append((value, m.start(), m.end()))
    return items


def check_loader(text, admitted):
    ts = tokens(text)
    vs = [v for v, _, _ in ts]
    spans = []
    for i, v in enumerate(vs):
        if v != 'import':
            continue
        try:
            end = vs.index(';', i + 1)
        except ValueError:
            raise Reject('UNSUPPORTED_JAVA: unterminated import') from None
        is_static = vs[i + 1] == 'static'
        path = ''.join(vs[i + 1 + is_static:end])
        if LOADER.search(path):
            if is_static or path not in admitted:
                raise Reject(f'UNKNOWN_LOADER_IMPORT: {path}')
            spans.append((i, end + 1))
    for a, b in spans:
        vs[a:b] = [';'] * (b - a)
    joined = ' '.join(vs)
    for prefix in LOADER.finditer(joined):
        raise Reject(f'UNCLASSIFIED_LOADER_REFERENCE: {joined[prefix.start():prefix.end() + 50]}')


def locate_all(text, anchor, rule_id, count=1):
    ts = tokens(text)
    needle = [t[0] for t in tokens(anchor)]
    if not needle:
        raise Reject(f'INVALID_ANCHOR: {rule_id}')
    values = [t[0] for t in ts]
    hits = [i for i in range(len(ts)) if values[i:i + len(needle)] == needle]
    if type(count) is not int or count < 1 or len(hits) != count:
        raise Reject(f'ANCHOR_COUNT: {rule_id}: expected {count}, got {len(hits)}')
    return ts, values, [(start, start + len(needle) - 1) for start in hits]


def locate(text, anchor, rule_id, method=False):
    ts, values, [(start, end)] = locate_all(text, anchor, rule_id)
    if method:
        if values[end] != '{':
            raise Reject(f'INVALID_METHOD_ANCHOR: {rule_id}')
        depth = 1
        while depth:
            end += 1
            if end == len(ts):
                raise Reject(f'UNBALANCED_METHOD: {rule_id}')
            depth += (values[end] == '{') - (values[end] == '}')
    return ts[start][1], ts[end][2]


def json_unique(text):
    def unique(pairs):
        obj = {}
        for k, v in pairs:
            if k in obj:
                raise Reject(f'DUPLICATE_JSON_KEY: {k}')
            obj[k] = v
        return obj
    def reject_constant(value):
        raise Reject(f'INVALID_JSON_CONSTANT: {value}')

    return json.loads(text, object_pairs_hook=unique, parse_constant=reject_constant)


def file_path(value):
    if not isinstance(value, str):
        raise Reject('INVALID_PATH: expected string')
    path = PurePosixPath(value)
    if (path.is_absolute() or '..' in path.parts or value != path.as_posix() or not path.parts
            or '\\' in value or any(ord(ch) < 32 for ch in value)):
        raise Reject(f'INVALID_PATH: {value}')
    return path


def read_regular(root, rel):
    """Reject missing/symlink/non-regular input, including symlinked parents."""
    path = root
    try:
        for part in rel.parts[:-1]:
            path /= part
            if not stat.S_ISDIR(path.lstat().st_mode):
                raise Reject(f'MISSING_OR_NONREGULAR_FILE: {rel}')
        path /= rel.name
        mode = path.lstat().st_mode
        if not stat.S_ISREG(mode) or mode & stat.S_IXUSR:
            raise Reject(f'MISSING_OR_NONREGULAR_FILE: {rel}')
        return path.read_bytes()
    except FileNotFoundError:
        raise Reject(f'MISSING_OR_NONREGULAR_FILE: {rel}') from None


def derive(path, raw, entry):
    kind = entry['kind']
    text = raw.decode('utf-8')
    if kind in ('java', 'slice', 'override', 'fluid-storage'):
        check_loader(text, entry['loader_imports'])
    if kind == 'java' and 'source_sha256' in entry and sha(raw) != entry['source_sha256']:
        raise Reject('TOUCHED_PINNED_SOURCE: changed Java input; review the projection')
    if kind == 'fluid-storage':
        if sha(raw) != entry['source_sha256']:
            raise Reject('UNREVIEWED_F02_SOURCE: source SHA-256 changed')
        text, rules = project_fluid_storage.transform(path, text)
        check_loader(text, [])
        banner = f'// Projected from {path}; LGPL-3.0, see LICENSE. Generated for Fabric; do not edit.\n'
        return (banner + text).encode(), rules
    if kind == 'review-only':
        if sha(raw) != entry['source_sha256']:
            raise Reject('UNREVIEWED_OMISSION: changed input')
        return None, [entry['id']]
    if kind == 'override':
        if sha(raw) != entry['source_sha256']:
            raise Reject('TOUCHED_OVERRIDE: source SHA-256 changed; re-review the owned replacement')
        owned_path = file_path(entry['owned'])
        if owned_path.parts[0] != 'owned':
            raise Reject('INVALID_OWNED_PATH: expected a file under fabric/owned/')
        owned = read_regular(FABRIC, owned_path)
        if sha(owned) != entry['owned_sha256']:
            raise Reject('TOUCHED_OWNED_FILE: replacement SHA-256 changed without review')
        check_loader(owned.decode('utf-8'), [])
        return owned, [entry['id']]
    if kind == 'resource':
        value = json_unique(text)
        if not isinstance(value, dict) or not value or not all(isinstance(v, str) for v in value.values()):
            raise Reject('RESOURCE_SHAPE: expected a language map of strings')
        if any(LOADER.search(v) for v in value.values()):
            raise Reject('UNCLASSIFIED_LOADER_REFERENCE: language map')
        return raw, [entry['id']]
    if kind == 'slice':
        for rule in entry.get('required_imports', []):
            locate(text, rule['match'], rule['id'])
        regions = []
        for rule in entry['rules']:
            a, b = locate(text, rule['match'], rule['id'], rule.get('method', False))
            regions.append((a, b))
        outside = text
        last = len(text)
        for a, b in sorted(regions, reverse=True):
            if b > last:
                raise Reject('OVERLAPPING_ANCHORS')
            outside = outside[:a] + '<F04-region>' + outside[b:]
            last = a
        if sha(outside.encode()) != entry['outside_sha256']:
            raise Reject('UNREVIEWED_OUTSIDE_SLICE: changed tokens or text outside selected ranges')
        text = entry['prefix'] + '\n\n'.join(text[a:b] for a, b in regions) + '\n}\n'
    elif kind == 'java':
        for rule in entry['rules']:
            count = rule.get('count', 1)
            if count != 1 and 'source_sha256' not in entry:
                raise Reject(f'UNPINNED_REPEATED_ANCHOR: {rule["id"]}')
            ts, _, hits = locate_all(text, rule['match'], rule['id'], count)
            end = len(text)
            for start, stop in reversed(hits):
                a, b = ts[start][1], ts[stop][2]
                if b > end:
                    raise Reject(f'OVERLAPPING_ANCHORS: {rule["id"]}')
                text = text[:a] + rule['replace'] + text[b:]
                end = a
    else:
        raise Reject(f'INVALID_KIND: {kind}')
    check_loader(text, [])
    notice = f'// Projected from {path}; LGPL-3.0, see LICENSE. Generated for Fabric; do not edit.\n'
    return (notice + text).encode(), [r['id'] for r in entry.get('required_imports', []) + entry['rules']]


def check_pin(repo, commit):
    if not isinstance(commit, str) or not re.fullmatch('[0-9a-f]{40}', commit):
        raise Reject('INVALID_PIN: expected a full commit SHA')
    try:
        if git(repo, 'cat-file', '-t', commit).strip() == b'commit':
            return
    except Reject:
        pass
    raise Reject(f'INVALID_PIN: Git commit {commit} is not available; fetch the reviewed native history')


def git_records(repo, *args):
    for record in git(repo, *args).split(b'\0'):
        if record:
            header, path = record.split(b'\t', 1)
            yield path.decode('utf-8'), header


def tree(repo, commit, paths):
    return dict(git_records(repo, 'ls-tree', '-z', '--full-tree', commit, '--', *paths))


def project(repo, profile_bytes, asserted_commit=None):
    profile = json_unique(profile_bytes.decode())
    base = profile['baseline']
    commit = profile['native_commit']
    if asserted_commit is not None and asserted_commit != commit:
        raise Reject(f'PROFILE_PIN_MISMATCH: profile requires {commit}; got {asserted_commit}')
    check_pin(repo, base)
    check_pin(repo, commit)
    try:
        git(repo, 'merge-base', '--is-ancestor', base, commit)
    except Reject:
        raise Reject(f'BASE_NOT_ANCESTOR: {base} is not an ancestor of {commit}') from None
    entries = profile['entries']
    if not isinstance(entries, dict) or not entries:
        raise Reject('INVALID_PROFILE: expected a nonempty entries map')
    paths = sorted(entries)
    fluid_paths = {path for path, entry in entries.items() if isinstance(entry, dict) and entry.get('kind') == 'fluid-storage'}
    if fluid_paths and fluid_paths != project_fluid_storage.PATHS:
        raise Reject('INVALID_F02_CLOSURE: require all seven reviewed fluid-storage sources')
    for path in paths:
        if file_path(path).parts[:3] not in {('src', 'main', 'java'), ('src', 'main', 'resources')}:
            raise Reject(f'INVALID_SOURCE: {path}')
    changed = set(git(repo, 'diff-tree', '--no-commit-id', '-r', '--no-renames', '--name-only', '-z',
                      base, commit).decode().split('\0')) - {''}
    unknown = sorted(changed - entries.keys())
    if unknown:
        raise Reject('UNCLASSIFIED_DELTA: ' + ', '.join(unknown))

    pinned = tree(repo, commit, paths)
    head = tree(repo, 'HEAD', paths)
    index = {}
    for path, header in git_records(repo, 'ls-files', '--stage', '-z', '--', *paths):
        index.setdefault(path, []).append(header)

    results, ledger, failures = {}, [], []
    for path in paths:
        entry = entries[path]
        try:
            listing = pinned.get(path, b'')
            if not listing.startswith(REGULAR_BLOB + b' '):
                raise Reject('MISSING_OR_NONREGULAR_SOURCE: expected a tracked 100644 blob')
            oid = listing.split()[2]
            if head.get(path) != listing:
                raise Reject('CHECKOUT_HEAD_DRIFT: selected HEAD path differs from the reviewed pin')
            if index.get(path) != [b'100644 ' + oid + b' 0']:
                raise Reject('CHECKOUT_INDEX_DRIFT: selected index path differs from the reviewed pin')
            raw = git(repo, 'cat-file', 'blob', oid.decode('ascii'))
            try:
                worktree = read_regular(repo, file_path(path))
            except Reject as exc:
                raise Reject(f'CHECKOUT_WORKTREE_DRIFT: {exc}') from None
            if worktree != raw:
                raise Reject('CHECKOUT_WORKTREE_DRIFT: selected worktree bytes differ from the reviewed pin')
            generated, rules = derive(path, raw, entry)
            row = dict(source=path, source_sha256=sha(raw), mode=entry['kind'], rules=rules)
            if entry['kind'] == 'override':
                row.update(owned=entry['owned'], owned_sha256=entry['owned_sha256'])
            if generated is not None:
                dest = file_path(entry['output'])
                out = dest.as_posix()
                if (len(dest.parts) < 2 or
                        (entry['kind'] == 'resource' and dest.parts[0] != 'resources') or
                        (entry['kind'] != 'resource' and
                         (dest.parts[0] not in {'java', 'fixtureJava'} or dest.suffix != '.java'))):
                    raise Reject(f'INVALID_OUTPUT: {out}')
                if any(out.casefold() == p.casefold() or out.casefold().startswith(p.casefold() + '/')
                       or p.casefold().startswith(out.casefold() + '/') for p in results):
                    raise Reject(f'OUTPUT_COLLISION: {out}')
                row.update(output=out, output_sha256=sha(generated))
                results[out] = generated
            ledger.append(row)
        except (Reject, UnicodeError, ValueError) as exc:
            failures.append(f'{path}: {exc}')
    if failures:
        raise Reject('\n'.join(failures))
    metadata = dict(schema=1, commit=commit, baseline=base, profile_sha256=sha(profile_bytes),
                    projector_sha256=sha(Path(__file__).read_bytes()), entries=ledger)
    if fluid_paths:
        metadata['fluid_storage_projector_sha256'] = sha(Path(project_fluid_storage.__file__).read_bytes())
    results['ledger.json'] = (json.dumps(metadata,
        ensure_ascii=False, indent=2, sort_keys=True) + '\n').encode()
    return results


def output_path(out):
    out = out.absolute()
    if (out == BUILD or not out.is_relative_to(BUILD) or '..' in out.parts or out.resolve() != out):
        raise Reject('INVALID_OUTPUT: choose a non-symlinked directory below fabric/build/')
    return out


def check_output(out, results):
    expected_dirs = {p.as_posix() for name in results for p in PurePosixPath(name).parents}
    seen = set()
    pending = [out]
    while pending:
        path = pending.pop()
        name = path.relative_to(out).as_posix()
        mode = path.lstat().st_mode if path.exists() or path.is_symlink() else 0
        if stat.S_ISDIR(mode) and name in expected_dirs:
            pending.extend(path.iterdir())
        elif stat.S_ISREG(mode) and not (mode & stat.S_IXUSR) and name in results:
            if path.read_bytes() != results[name]:
                raise Reject(f'OUTPUT_DRIFT: modified {name}')
            seen.add(name)
        else:
            raise Reject(f'OUTPUT_DRIFT: unexpected or missing {name}')
    if seen != results.keys():
        raise Reject(f'OUTPUT_DRIFT: missing {min(results.keys() - seen)}')


def publish(out, results):
    try:
        check_output(out, results)
        return 'unchanged'
    except Reject:
        # Keep unrelated directories safe if someone mistypes --out. The normal
        # output includes a ledger; an intentionally wiped output can be removed.
        if out.exists() and (not out.is_dir() or (any(out.iterdir()) and not (out / 'ledger.json').is_file())):
            raise Reject('INVALID_OUTPUT: refusing to replace a non-projection directory') from None
    out.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix='.projection-', dir=out.parent) as temp:
        temp = Path(temp)
        stage = temp / 'new'
        for path, data in sorted(results.items()):
            dest = stage / path
            dest.parent.mkdir(parents=True, exist_ok=True)
            dest.write_bytes(data)
        previous = temp / 'old'
        if out.exists():
            out.rename(previous)
        try:
            stage.rename(out)
        except OSError:
            if previous.exists():
                previous.rename(out)
            raise
    return 'generated'


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--repo', type=Path, default=REPO, help='native checkout root (default: this K&C repo)')
    parser.add_argument('--commit', help='optional assertion of the exact reviewed profile pin')
    parser.add_argument('--profile', type=Path, default=FABRIC / 'profiles/baseline.json')
    parser.add_argument('--out', type=Path, default=BUILD / 'projection')
    parser.add_argument('--check', action='store_true', help='verify existing outputs without writing')
    args = parser.parse_args()
    try:
        repo = args.repo.resolve()
        if Path(git(repo, 'rev-parse', '--show-toplevel').decode().rstrip('\n')) != repo:
            raise Reject('INVALID_REPO: --repo must be the checkout root')
        out = output_path(args.out)
        profile = args.profile.read_bytes()
        results = project(repo, profile, args.commit)
        if args.check:
            check_output(out, results)
            status = 'verified'
        else:
            status = publish(out, results)
    except (Reject, OSError, KeyError, TypeError, ValueError) as exc:
        print(f'F05 REJECT: {exc}', file=sys.stderr)
        return 2
    print(f'F05 OK: {status} {len(results) - 1} outputs + ledger at {json_unique(profile)["native_commit"]}')
    return 0


if __name__ == '__main__':
    sys.exit(main())
