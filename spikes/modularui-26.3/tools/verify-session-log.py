#!/usr/bin/env python3
"""Verify K13's dedicated-server production-dispatch regression."""
import argparse
import re
from pathlib import Path


def verify(log):
    mark = log.index('K13 session marked ')
    start = log.index('K13 dispatch prior ', mark)
    curr = log.index('K13 dispatch current ', start)
    end = log.index('K13 dispatch complete', curr)
    token = lambda prefix, text: int(re.search(prefix + r'(\d+)', text)[1])
    marked = token('K13 session marked ', log[mark:start])
    prior = token('K13 dispatch prior ', log[start:curr])
    current = token('K13 dispatch current ', log[curr:end])
    if not 0 < marked == prior < current:
        raise ValueError('The marked session was not replaced')
    if 'K13 action fill' in log[start:curr]:
        raise ValueError('Stale session reached action handler')
    if log[curr:end].count('K13 action fill') != 1:
        raise ValueError('Current session did not invoke exactly one action')
    return prior, current


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('server_log', type=Path)
    args = parser.parse_args()
    old, new = verify(args.server_log.read_text(errors='replace'))
    print(f'PASS: session {old} rejected; session {new} dispatched exactly once')
