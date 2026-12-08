#!/usr/bin/env python3
"""Show how two release JARs differ: entry order, entry metadata and entry contents (nested JARs included)."""

import hashlib
import io
import sys
import zipfile


def describe(left, right, prefix=""):
    a, b = zipfile.ZipFile(left), zipfile.ZipFile(right)
    names_a, names_b = a.namelist(), b.namelist()
    if names_a != names_b:
        print(f"{prefix}entry list differs: {len(names_a)} vs {len(names_b)}, same set: {set(names_a) == set(names_b)}")
    info_b = {i.filename: i for i in b.infolist()}
    for info in a.infolist():
        other = info_b.get(info.filename)
        if other is None:
            print(f"{prefix}only in first: {info.filename}")
            continue
        if (info.date_time, info.external_attr, info.compress_type) != (other.date_time, other.external_attr,
                                                                        other.compress_type):
            print(f"{prefix}metadata differs: {info.filename} {info.date_time} {other.date_time}")
        data_a, data_b = a.read(info.filename), b.read(info.filename)
        if data_a != data_b:
            print(f"{prefix}content differs: {info.filename} ({len(data_a)} vs {len(data_b)} bytes, "
                  f"{hashlib.sha256(data_a).hexdigest()[:12]} vs {hashlib.sha256(data_b).hexdigest()[:12]})")
            if info.filename.endswith(".jar"):
                describe(io.BytesIO(data_a), io.BytesIO(data_b), prefix + "  " + info.filename + "!")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit("Usage: python3 tools/compare-jars.py <first.jar> <second.jar>")
    describe(sys.argv[1], sys.argv[2])
