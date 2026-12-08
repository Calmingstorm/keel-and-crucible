#!/usr/bin/env python3
"""Compare a clean client/server generation with every checked-in 26.3 generated resource."""

import argparse
import hashlib
from pathlib import Path

from neon_asset_contract import check_neon_client, check_neon_server


def snapshot(directory, allowed_roots):
    files = {}
    for path in sorted(directory.rglob("*")):
        if not path.is_file():
            continue
        relative = path.relative_to(directory)
        if relative.parts[0] not in allowed_roots or relative.suffix != ".json":
            raise ValueError(f"Unexpected generated output: {path}")
        files[relative.as_posix()] = hashlib.sha256(path.read_bytes()).hexdigest()
    if not files:
        raise ValueError(f"Datagen produced no resources under {directory}")
    return files


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for argument in ("committed", "client", "server"):
        parser.add_argument(argument, type=Path)
    args = parser.parse_args()
    try:
        expected = snapshot(args.committed, {"assets", "data"})
        client = snapshot(args.client, {"assets", "data"})
        server = snapshot(args.server, {"data"})
        check_neon_client(lambda name: (args.client / name).read_bytes(), client)
        check_neon_server(lambda name: (args.server / name).read_bytes())
        # NeoForge 26.3 gathers reloadable registries in both launch modes.
        client_data = {key: value for key, value in client.items() if key.startswith("data/")}
        if any(server.get(key) != value for key, value in client_data.items()):
            raise ValueError("Client reloadable bootstrap differs from server output")
        actual = client | server
        if expected != actual:
            raise ValueError("Stale generated resources: "
                             f"missing={sorted(expected.keys() - actual.keys())}, "
                             f"extra={sorted(actual.keys() - expected.keys())}, "
                             f"changed={sorted(k for k in actual.keys() & expected.keys() if actual[k] != expected[k])}")
    except (KeyError, ValueError, OSError) as error:
        parser.exit(1, f"N09 datagen contract failed: {error}\n")
    print(f"N09 clean client/server output matches {len(actual)} checked-in files byte for byte")


if __name__ == "__main__":
    main()
