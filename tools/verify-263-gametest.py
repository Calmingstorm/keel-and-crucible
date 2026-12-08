#!/usr/bin/env python3
"""Fail unless the vanilla server completed exactly the explicitly selected case."""
import sys
import xml.etree.ElementTree as ET
from pathlib import Path


def main(report: Path, expected: str) -> None:
    try:
        suite = ET.parse(report).getroot()
    except (OSError, ET.ParseError) as error:
        raise SystemExit(f"GameTest report missing/invalid: {error}") from error
    cases = list(suite.iter('testcase'))
    names = [case.get('name') for case in cases]
    if names != [expected] or any(list(suite.iter(tag)) for tag in ('failure', 'error', 'skipped')):
        raise SystemExit(f"Expected exactly one passing case {expected}; report recorded {names}")
    print(f"Verified exactly one passing GameTest: {expected}")


if __name__ == '__main__':
    main(Path(sys.argv[1]), sys.argv[2])
