#!/usr/bin/env python3
"""Check native N10b declarations, packaged resources, and optional live GameTest evidence."""

import argparse
from collections import Counter
import hashlib
import json
from pathlib import Path
import re
import zipfile


ROOT = Path(__file__).resolve().parents[1]
CATALOG = "src/26.3/java/com/gregtechceu/gtceu/common/data/materials"
ROW = re.compile(r'^        \w+ = REGISTRATE\.material\("([^"\n]+)".*?;', re.M | re.S)


def require(ok, message):
    if not ok:
        raise ValueError(message)


def digest(data):
    return hashlib.sha256(data).hexdigest()


def verify(jar, log):
    manifest = json.loads((ROOT / "docs/neoforge-26.3-fluid-batch.json").read_text())
    rows = {row["id"]: row for row in manifest["rows"] if "port" in row}
    require(len({row["id"] for row in manifest["rows"]}) == len(manifest["rows"]), "duplicate manifest name")
    require(Counter(row["phase"] for row in rows.values()) == manifest["admitted_phases"], "wrong manifest phase totals")
    sources = {}
    for file in {row["port"] for row in rows.values()}:
        sources[file] = {m[1]: digest(m[0].encode()) for m in ROW.finditer((ROOT / CATALOG / file).read_text())}
    for id, row in rows.items():
        require(sources[row["port"]].get(id) == row["sha256"], f"unpinned declaration for {id}")

    phase_paths = {"GAS": "gaseous", "LIQUID": "liquid"}
    def tag(id):
        record = json.loads(jar.read(f"data/c/tags/fluid/{id}.json"))
        values = record["values"]
        require(not record.get("replace", False) and len(set(values)) == len(values), f"invalid c:{id} tag")
        return set(values)

    for phase, path in phase_paths.items():
        actual = tag(path)
        expected = {f"gtceu:{id}" for id, row in rows.items() if row["phase"] == phase}
        batch_values = {v for v in actual if v.startswith("gtceu:") and v[6:].removeprefix("flowing_") in rows}
        require(batch_values == expected, f"wrong admitted phase tag c:{path}")
    names = set(jar.namelist())
    langs = [json.loads(jar.read(f"assets/gtceu/lang/{locale}.json")) for locale in ("en_us", "en_ud")]
    for id, row in rows.items():
        require(tag(id) == {f"gtceu:{id}"}, f"c:{id} is not source-only")
        model = json.loads(jar.read(f"assets/gtceu/items/{id}_bucket.json"))["model"]
        flip = model.pop("flip_gas", False)
        require(flip == (row["phase"] == "GAS"), f"wrong bucket orientation flag for {id}")
        require(model == {
            "type": "neoforge:fluid_container", "fluid": f"gtceu:{id}",
            "cover_is_mask": False, "apply_fluid_luminosity": False,
            "textures": {"base": "minecraft:item/bucket", "fluid": "neoforge:item/mask/bucket_fluid_drip"},
        }, f"wrong model for {id} bucket")
        require(all(lang.get(f"material.gtceu.{id}") for lang in langs), f"missing translation for {id}")
        blockstate = f"assets/gtceu/blockstates/{id}.json"
        require((blockstate in names) == row.get("fluid_block", False)
                and f"assets/gtceu/blockstates/flowing_{id}.json" not in names, f"wrong blockstate scope for {id}")
        if row.get("fluid_block", False):
            require(json.loads(jar.read(f"assets/gtceu/models/block/{id}.json")) == {
                "textures": {"particle": f"gtceu:block/fluids/fluid.{id}"}
            }, f"wrong fluid block particle for {id}")
        if row["dust"]:
            for prefix, item in (("dusts", f"{id}_dust"), ("small_dusts", f"small_{id}_dust"),
                                 ("tiny_dusts", f"tiny_{id}_dust")):
                values = json.loads(jar.read(f"data/c/tags/item/{prefix}/{id}.json"))["values"]
                require(f"assets/gtceu/items/{item}.json" in names and values == [f"gtceu:{item}"], f"missing {item}")
    for name, expected in manifest["texture_sha256"].items():
        require(digest(jar.read(name)) == expected, f"texture differs from pinned main: {name}")

    if log:
        text = log.read_text()
        marker = re.search(r"KC263_FLUID_BATCH_IDS sources=\[([^\]]*)\] gases=\[([^\]]*)\]", text)
        require(marker, "batch live-identity marker missing")
        live, gases = (set(group.split(", ")) for group in marker.groups())
        require({f"gtceu:{id}" for id in rows} <= live, "admitted source missing at runtime")
        require({id for id in live if id[6:] in rows} & gases ==
                {f"gtceu:{id}" for id, row in rows.items() if row["phase"] == "GAS"}, "live phase mismatch")
        # A coordinated storage branch may add its own Bismuth family, but excluded rows must not leak.
        excluded = {f'gtceu:{row["id"]}' for row in manifest["rows"]
                    if "excluded" in row and "storage_branch_owned" not in row["excluded"]}
        require(not (live & excluded), f"excluded rows registered: {sorted(live & excluded)}")
    print(f"Verified {len(rows)} pinned declarations, their bucket models/tags and {len(manifest['texture_sha256'])} texture files")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("jar", type=Path)
    parser.add_argument("--gametest-log", type=Path)
    args = parser.parse_args()
    try:
        with zipfile.ZipFile(args.jar) as artifact:
            verify(artifact, args.gametest_log)
    except (KeyError, OSError, ValueError, zipfile.BadZipFile) as error:
        parser.exit(1, f"N10b fluid batch: {error}\n")
