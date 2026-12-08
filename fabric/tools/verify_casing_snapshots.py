#!/usr/bin/env python3
"""Check admitted casing registrations and tag memberships against all native phases."""

import argparse
import re
from pathlib import Path

from diff_registry_snapshots import PHASES, read_snapshot
from project import REPO, Reject
from project_casings import derive, TAG_PATHS


def verify(fabric, native, projected):
    source = projected['java/com/gregtechceu/gtceu/common/data/GTCasingBlocks.java'].decode()
    ids = {'gtceu:' + path for path in re.findall(r' = FabricCasings\.\w+\("([a-z_]+)"\);', source)}
    loot_ids = {'gtceu:blocks/' + value.split(':', 1)[1] for value in ids}
    tags = {f'{ns}:{name}' for f in TAG_PATHS
            for _, ns, _, _, name in [f.removesuffix('.json').split('/', 4)]}
    issues = []
    for phase in PHASES:
        views = [run[phase]['registries'] for run in (fabric, native)]
        for registry, selected in (('minecraft:block', ids), ('minecraft:item', ids),
                                   ('minecraft:loot_table', loot_ids)):
            rows = [[row for row in graph.get(registry, {}).get('entries', []) if row['id'] in selected]
                    for graph in views]
            for name, found in zip(('Fabric', 'NeoForge'), rows, strict=True):
                if {row['id'] for row in found} != selected or not all(row['bound'] for row in found):
                    issues.append(f'{phase}/{registry}: {name} missing casing entries or bound holders')
            if registry != 'minecraft:loot_table' and [row['id'] for row in rows[0]] != [row['id'] for row in rows[1]]:
                issues.append(f'{phase}/{registry}: relative casing declaration order differs')
        for tag in sorted(tags):
            values = [graph.get('minecraft:block', {}).get('tags', {}).get(tag) for graph in views]
            if None in values or [v for v in values[0] if v in ids] != [v for v in values[1] if v in ids]:
                issues.append(f'{phase}/minecraft:block/{tag}: casing membership or order differs')
    return issues, len(ids)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--fabric', type=Path, required=True)
    parser.add_argument('--native', type=Path, required=True)
    args = parser.parse_args()
    try:
        fabric = {phase: read_snapshot(args.fabric / f'{phase}.json', 'fabric', phase) for phase in PHASES}
        native = {phase: read_snapshot(args.native / f'{phase}.json', 'neoforge', phase) for phase in PHASES}
        issues, count = verify(fabric, native, derive(REPO))
    except (OSError, ValueError, KeyError, Reject) as exc:
        parser.exit(2, f'Invalid casing evidence: {exc}\n')
    if issues:
        parser.exit(1, 'Casing subset verification failed:\n' + '\n'.join(issues) + '\n')
    print(f'{count} casing block/item pairs and loot tables bound in all phases. '
          'Relative block/item order and ordered casing membership of four mining tags match NeoForge.')


if __name__ == '__main__':
    main()
