#!/usr/bin/env python3
"""Verify the packaged 26.3 Configuration, ModularUI and EvalEx boundaries."""

import hashlib
import io
import json
import sys
from pathlib import Path
from zipfile import ZipFile

try:
    import tomllib
except ModuleNotFoundError:
    import tomli as tomllib


DESCRIPTOR = "META-INF/neoforge.mods.toml"
CONFIG_SHA = "1016889fcd2569e6e436c76ca6b6be4291fa1099081666f6926e15ebdab6a788"
VERSION = "3.3.1-kc-n23.1"
MUI = ("com.keel.crucible", "modularui-26.3")
REGISTRATE = ("com.keel.crucible", "registrate-26.3")
EVALEX = ("com.ezylang", "EvalEx")
NOTICES = {"LICENSE", "SOURCE-NOTICE.md", "licenses/Apache-2.0.txt", "licenses/GPL-3.0.txt"}


def require(condition, message):
    if not condition:
        raise ValueError(message)


def descriptor(jar):
    return tomllib.loads(jar.read(DESCRIPTOR).decode())


def nested(jar):
    rows = json.loads(jar.read("META-INF/jarjar/metadata.json"))["jars"]
    coordinates = {(row["identifier"]["group"], row["identifier"]["artifact"]): row for row in rows}
    paths = {row["path"] for row in rows}
    names = jar.namelist()
    require(len(set(names)) == len(names), "archive has duplicate ZIP entries")
    require(len(coordinates) == len(rows) == len(paths)
            and {name for name in names if name.endswith(".jar")} == paths,
            "duplicate or undeclared nested library")
    return coordinates


def dependency(doc, owner, dep, allowed, ordering="NONE"):
    expected = {"modId": dep, "type": "required", "versionRange": allowed, "ordering": ordering, "side": "BOTH"}
    require([row for row in doc["dependencies"][owner] if row["modId"] == dep] == [expected],
            f"wrong {owner} dependency on {dep}")


def verify(product, ui, official, source):
    require(hashlib.sha256(official.read_bytes()).hexdigest() == CONFIG_SHA, "unexpected official Configuration bytes")
    with ZipFile(official) as config:
        doc = descriptor(config)
        require([(mod["modId"], mod["version"]) for mod in doc["mods"]] == [("configuration", "4.1.5")],
                "wrong official Configuration ID or version")
        require(all(row["config"] in config.namelist() for row in doc["mixins"]), "Configuration mixin file missing")

    with ZipFile(product) as parent:
        doc = descriptor(parent)
        dependency(doc, "gtceu", "configuration", "[4.1.5,4.2)", "AFTER")
        dependency(doc, "gtceu", "modularui", f"[{VERSION}]")
        names = parent.namelist()
        require(not any(name.startswith(("brachy/modularui/", "dev/toma/configuration/", "com/ezylang/evalex/"))
                        for name in names), "flattened runtime dependency in the parent")
        deps = nested(parent)
        require(deps.keys() == {REGISTRATE, MUI}, "expected exactly Registrate and ModularUI in the parent")
        row = deps[MUI]
        # MDG emits a lower-bound selector for project dependencies. The mod descriptor
        # above enforces the exact compatible version even if another mod contributes a newer JIJ.
        require(row["version"] == {"range": f"[{VERSION},)", "artifactVersion": VERSION}
                and row["isObfuscated"] is False, "incorrect ModularUI Jar-in-Jar identity")
        binary = parent.read(row["path"])
        require(binary == ui.read_bytes(), "nested and standalone ModularUI differ")
        with ZipFile(io.BytesIO(binary)) as lib:
            lib_names = set(lib.namelist())
            doc = descriptor(lib)
            require([(mod["modId"], mod["version"]) for mod in doc["mods"]] == [("modularui", VERSION)],
                    "wrong ModularUI mod ID/version")
            require(doc["mixins"] == [{"config": "modularui.mixins.json"}] and "modularui.mixins.json" in lib_names,
                    "missing or duplicated ModularUI Mixin configuration")
            require(doc["accessTransformers"] == [{"file": "META-INF/accesstransformer.cfg"}]
                    and "META-INF/accesstransformer.cfg" in lib_names, "ModularUI AT missing")
            require(NOTICES <= lib_names, "ModularUI binary notices missing")
            require(not any(name.startswith(("com/ezylang/", "dev/toma/", "kc13", "com/gregtechceu/kc263test/"))
                            for name in lib_names), "unexpected library or test fixture in ModularUI")
            deps = nested(lib)
            require(deps.keys() == {EVALEX}, "EvalEx must be the sole nested dependency of ModularUI")
            row = deps[EVALEX]
            require(row["version"]["artifactVersion"] == "3.6.0" and row["isObfuscated"] is False, "wrong EvalEx")
            with ZipFile(io.BytesIO(lib.read(row["path"]))) as expr:
                names = set(expr.namelist())
                require(DESCRIPTOR not in names and "com/ezylang/evalex/Expression.class" in names
                        and not any(name.endswith(".jar") for name in names), "EvalEx must be a non-mod library")

    with ZipFile(source) as src:
        names = set(src.namelist())
        require(NOTICES | {"build.gradle", "lombok.config"} <= names and
                any(name.startswith("brachy/modularui/") and name.endswith(".java") for name in names),
                "incomplete corresponding ModularUI sources")
    print(f"N23: external Configuration 4.1.5; replaceable {MUI[1]}:{VERSION}; one EvalEx 3.6.0 library")


if __name__ == "__main__":
    try:
        verify(*map(Path, sys.argv[1:]))
    except (KeyError, OSError, ValueError) as error:
        sys.exit(f"N23 artifact contract failed: {error}")
