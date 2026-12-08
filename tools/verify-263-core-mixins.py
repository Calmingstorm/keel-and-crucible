#!/usr/bin/env python3
"""Verify the 26.3 core transform archive and its natural server-startup witnesses."""

import argparse
from collections import Counter
import json
from pathlib import Path
import re
import zipfile

try:
    import tomllib
except ModuleNotFoundError:
    import tomli as tomllib  # Python 3.10 CI, provisioned by the workflow.


CONFIG = "gtceu.26.3.mixins.json"
AT = "META-INF/accesstransformer.cfg"
MIXIN_PACKAGE = "com.gregtechceu.gtceu.core.mixins"
PLUGIN = "com.gregtechceu.gtceu.core.MixinStartupWitness"
TARGETS = {
    "BlockStateAccessor": "net.minecraft.world.level.block.state.BlockBehaviour$BlockStateBase",
    "MappedRegistryAccessor": "net.minecraft.core.MappedRegistry",
    "ReloadableRecipeRegistryMixin": "net.minecraft.server.ReloadableServerRegistries",
    "neoforge.GameDataMixin": "net.neoforged.neoforge.registries.GameData",
}
MARKER = "KC263_MIXIN_APPLIED "


def require(predicate, message):
    if not predicate:
        raise ValueError(message)


def unique_object(pairs):
    obj = dict(pairs)
    require(len(obj) == len(pairs), "duplicate keys in Mixin JSON")
    return obj


def check_archive(path):
    with zipfile.ZipFile(path) as jar:
        names = jar.namelist()
        require(len(set(names)) == len(names), "duplicate production ZIP entries")
        metadata = tomllib.loads(jar.read("META-INF/neoforge.mods.toml").decode())
        require(metadata.get("mixins") == [{"config": CONFIG}], "wrong or duplicate FML Mixin registration")
        require(metadata.get("accessTransformers") == [{"file": AT}], "wrong or duplicate FML AT registration")
        manifest = jar.read("META-INF/MANIFEST.MF").decode()
        require(not re.search(r"(?im)^MixinConfigs:", manifest), "duplicate Mixin declaration via JAR manifest")

        require([name for name in names if name.endswith(".mixins.json")] == [CONFIG], "legacy Mixin config shipped")
        require(not any(name.endswith((".refmap.json", "-refmap.json")) for name in names), "unexpected refmap shipped")
        config = json.loads(jar.read(CONFIG), object_pairs_hook=unique_object)
        require(config == {
            "required": True,
            "minVersion": "0.8",
            "package": MIXIN_PACKAGE,
            "compatibilityLevel": "JAVA_25",
            "plugin": PLUGIN,
            "mixins": list(TARGETS),
            "injectors": {"defaultRequire": 1},
        }, "unexpected active Mixin config")
        package = MIXIN_PACKAGE.replace(".", "/") + "/"
        classes = {name for name in names if name.startswith(package) and name.endswith(".class")}
        require(classes == {package + name.replace(".", "/") + ".class" for name in TARGETS},
                "missing active or packaged inactive K&C Mixin classes")
        require(PLUGIN.replace(".", "/") + ".class" in names, "missing startup witness class")
        require(not any(name.startswith(("com/gregtechceu/kc263test/", "assets/kc263test/", "data/kc263test/"))
                        for name in names), "GameTest mod content leaked into production")

        rules = [line.split("#", 1)[0].split() for line in jar.read(AT).decode().splitlines()]
        require([rule for rule in rules if rule] == [["public", "net.minecraft.world.entity.item.ItemEntity", "pickupDelay"]],
                "expected exactly the named public ItemEntity.pickupDelay AT")
    print("Core Mixin and AT archive contract passed")


def check_startup(path):
    expected = Counter(f"{MIXIN_PACKAGE}.{mixin} -> {target}" for mixin, target in TARGETS.items())
    seen = Counter()
    for line in path.read_text(encoding="utf-8").splitlines():
        if MARKER in line:
            seen[line.split(MARKER, 1)[1].strip()] += 1
    require(seen == expected, f"wrong Mixin startup witnesses; missing={dict(expected - seen)}, extra={dict(seen - expected)}")
    print("Core Mixin startup contract passed (four exact applications)")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("check", choices=("archive", "startup"))
    parser.add_argument("path", type=Path)
    args = parser.parse_args()
    try:
        (check_archive if args.check == "archive" else check_startup)(args.path)
    except (OSError, ValueError, KeyError, zipfile.BadZipFile) as error:
        parser.exit(1, f"N35 {args.check}: {error}\n")


if __name__ == "__main__":
    main()
