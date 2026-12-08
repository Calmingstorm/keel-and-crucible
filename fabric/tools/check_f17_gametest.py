#!/usr/bin/env python3
"""Require realized registration parity and a completed result for every live test."""

import argparse
from pathlib import Path
from xml.etree import ElementTree as ET

from check_gametest import EXPECTED as LOADER_REQUIRED


def read_discovery(path):
    entries = {}
    for line in path.read_text(encoding='utf-8').splitlines():
        fields = line.split('\t')
        if len(fields) != 11 or fields[1] not in ('true', 'false') or not fields[0]:
            raise ValueError(f'{path}: invalid discovery row: {line!r}')
        key = fields[0]
        if key in entries:
            raise ValueError(f'{path}: duplicate discovery ID {key}')
        entries[key] = tuple(fields[1:])
    if not entries:
        raise ValueError(f'{path}: no discovered tests')
    return entries


def verify(report, discovery, expected, *, canonical):
    discovery = read_discovery(discovery)
    expected = read_discovery(expected)
    generated = {key for key in discovery if '.' not in key}
    if missing := (expected.keys() | LOADER_REQUIRED) - discovery.keys():
        raise ValueError(f'missing discovered tests: {sorted(missing)}')
    if unexpected := generated - expected.keys():
        raise ValueError(f'unexpected generated tests: {sorted(unexpected)}')
    for key, row in expected.items():
        if discovery[key] != row:
            raise ValueError(f'discovery metadata changed for {key}: expected {row}, got {discovery[key]}')
    for key in LOADER_REQUIRED:
        if discovery[key][0] != 'true':
            raise ValueError(f'required loader test was optionalized: {key}')

    allow_optional_failure = {'wireless_transmitter_cover_test'} if canonical else set()
    seen, optional_failures = set(), []
    for case in ET.parse(report).findall('.//testcase'):
        key = case.attrib['name']
        if key in seen or key not in discovery:
            raise ValueError(f'duplicate or undiscovered XML result: {key}')
        seen.add(key)
        required, template, *_ = discovery[key]
        if case.attrib.get('classname') != template:
            raise ValueError(f'XML fixture differs from discovery for {key}')
        if any(case.find(tag) is not None for tag in ('failure', 'error', 'skipped')):
            # Minecraft's JUnit reporter emits <skipped> for a failed optional test.
            if (required == 'true' or key not in allow_optional_failure or
                    case.find('failure') is not None or case.find('error') is not None):
                raise ValueError(f'GameTest did not pass: {key}')
            optional_failures.append(key)
    if missing := discovery.keys() - seen:
        raise ValueError(f'missing XML results: {sorted(missing)}')
    return sum(flags[0] == 'true' for flags in expected.values()), len(seen), optional_failures


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    for param in ('report', 'discovery', 'expected'):
        parser.add_argument(f'--{param}', required=True, type=Path)
    parser.add_argument('--canonical', action='store_true')
    args = parser.parse_args()
    try:
        required, total, optional_failures = verify(args.report, args.discovery, args.expected, canonical=args.canonical)
    except (OSError, ValueError, KeyError, ET.ParseError) as exc:
        parser.exit(1, f'GameTest verification failed: {exc}\n')
    print(f'{"Canonical" if args.canonical else "Harness pilot (not canonical parity)"}: '
          f'{required} required generated tests and {total} total tests verified; '
          f'allowlisted optional failures: {optional_failures}')
