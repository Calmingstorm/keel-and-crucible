#!/usr/bin/env python3
"""Verify the N09 packaged boundary; registry identity and placement are separate runtime gates."""

import argparse
from collections import Counter
import hashlib
import io
import json
from pathlib import Path
import struct
import zipfile

from neon_asset_contract import check_neon_client, check_neon_packaged_texture, check_neon_server

try:
    import tomllib
except ModuleNotFoundError:
    import tomli as tomllib  # Python 3.10 CI, provisioned by the workflow.


GROUP = "com.keel.crucible"
ARTIFACT = "registrate-26.3"
VERSION = "26.3.0-kc-n09.1"
PACKAGE = "com/tterrag/registrate/"
META = "META-INF/jarjar/metadata.json"
LICENSE_HASH = "1f256ecad192880510e84ad60474eab7589218784b9a50bc7ceee34c2b91f1d5"


def require(predicate, message):
    if not predicate:
        raise ValueError(message)


def document(jar, name):
    return json.loads(jar.read(name))


def entries(jar, label):
    names = Counter(jar.namelist())
    require(all(count == 1 for count in names.values()), f"duplicate ZIP entries in {label}")
    return set(names)


def registrate_classes(jar):
    for name in jar.namelist():
        logical_name = name.split("/", 3)[-1] if name.startswith("META-INF/versions/") else name
        if logical_name.startswith(PACKAGE) and logical_name.endswith(".class"):
            yield name


def check_peer(jar, label):
    require(not list(registrate_classes(jar)), f"another Registrate provider in {label}")
    for name in jar.namelist():
        if name.endswith(".jar"):
            with zipfile.ZipFile(io.BytesIO(jar.read(name))) as nested:
                check_peer(nested, f"{label}!/{name}")


def check_assets(jar):
    root = "assets/gtceu"
    for item_id, model_id in {"rubber_sign": "item/rubber_sign", "rubber_planks": "block/rubber_planks"}.items():
        definition = document(jar, f"{root}/items/{item_id}.json")
        require(definition.get("model") == {"type": "minecraft:model", "model": f"gtceu:{model_id}"},
                f"{item_id} item definition does not resolve to its own model")
        model = document(jar, f"{root}/models/{model_id}.json")
        texture_slot, texture_id = ("layer0", "item/rubber_sign") if item_id == "rubber_sign" else ("all", "block/rubber_planks")
        require(model["textures"][texture_slot] == f"gtceu:{texture_id}", f"wrong {item_id} texture reference")
        require(jar.read(f"{root}/textures/{texture_id}.png").startswith(b"\x89PNG\r\n\x1a\n"), f"bad {texture_id} texture")
    sign_texture = jar.read(f"{root}/textures/block/rubber_sign.png")
    require(sign_texture.startswith(b"\x89PNG\r\n\x1a\n") and struct.unpack(">II", sign_texture[16:24]) == (32, 32),
            "rubber sign block texture must use the 26.3 32x32 layout")

    expected_blockstates = {
        "rubber_sign": {f"rotation={n}" for n in range(16)},
        "rubber_wall_sign": {f"facing={way}" for way in ("north", "east", "south", "west")},
        "rubber_planks": {""},
    }
    # In the 26.3 default layouts both signs break into the standing sign item.
    for block_id, expected_variants in expected_blockstates.items():
        variants = document(jar, f"{root}/blockstates/{block_id}.json")["variants"]
        require(set(variants) == expected_variants, f"wrong {block_id} variant coverage")
        for state, value in variants.items():
            model = (f"rubber_sign_rot_{int(state.split('=')[1]) % 4}" if block_id == "rubber_sign" else block_id)
            require(value["model"] == f"gtceu:block/{model}", f"wrong model for {block_id} {state}")
            data = document(jar, f"{root}/models/block/{model}.json")
            if block_id != "rubber_planks":
                parent = f"template_sign_rot_{int(state.split('=')[1]) % 4}" if block_id == "rubber_sign" else "template_wall_sign"
                require(data["parent"] == f"minecraft:block/{parent}"
                        and data["textures"] == {"all": "gtceu:block/rubber_sign", "particle": "gtceu:block/rubber_planks"},
                        f"wrong baked sign model {model}")
        loot = document(jar, f"data/gtceu/loot_table/blocks/{block_id}.json")
        drops = {entry.get("name") for pool in loot["pools"] for entry in pool["entries"] if entry.get("type") == "minecraft:item"}
        expected_drop = "rubber_sign" if block_id == "rubber_wall_sign" else block_id
        require(drops == {f"gtceu:{expected_drop}"}, f"wrong loot for {block_id}")

    for tag, expected in {
        "block/planks": {"gtceu:rubber_planks"},
        "block/standing_signs": {"gtceu:rubber_sign"},
        "block/wall_signs": {"gtceu:rubber_wall_sign"},
        "block/mineable/axe": {"gtceu:rubber_planks", "gtceu:rubber_sign", "gtceu:rubber_wall_sign"},
        "item/planks": {"gtceu:rubber_planks"},
        "item/signs": {"gtceu:rubber_sign"},
    }.items():
        values = document(jar, f"data/minecraft/tags/{tag}.json")["values"]
        require(len(values) == len(expected) and set(values) == expected, f"wrong tag content: {tag}")
    lang = document(jar, f"{root}/lang/en_us.json")
    require(lang.get("block.gtceu.rubber_sign") == "Rubber Sign"
            and lang.get("block.gtceu.rubber_planks") == "Rubber Planks"
            and lang.get("block.gtceu.rubber_wall_sign") == "Rubber Wall Sign", "missing generated translations")
    check_material_dust_assets(jar, root, lang)
    check_material_storage_assets(jar, root, lang)
    check_solid_catalog_assets(jar, root)
    check_neon_client(jar.read, set(jar.namelist()))
    check_neon_server(jar.read)
    check_neon_packaged_texture(jar.read)


def check_material_dust_assets(jar, root, lang):
    dusts = {"barium": "metallic", "bismuth": "metallic", "boron": "dull", "caesium": "shiny", "calcium": "metallic",
             "iodine": "shiny", "phosphorus": "dull", "sodium": "metallic"}
    for prefix, pattern, tag, icon, name in (
        ("dust", "{}_dust", "dusts", "dust", "%s Dust"),
        ("small_dust", "small_{}_dust", "small_dusts", "dust_small", "Small Pile of %s Dust"),
        ("tiny_dust", "tiny_{}_dust", "tiny_dusts", "dust_tiny", "Tiny Pile of %s Dust"),
    ):
        require(lang.get(f"tag_prefix.gtceu.{prefix}") == name, f"wrong translation for {prefix}")
        parent = f"data/c/tags/item/{tag}"
        expected = sorted(f"gtceu:{pattern.format(material)}" for material in dusts)
        require(set(expected) <= set(document(jar, f"{parent}.json")["values"]), f"missing baseline contents for c:{tag}")
        for material, icon_set in dusts.items():
            item = pattern.format(material)
            require(lang.get(f"material.gtceu.{material}") == material.capitalize(), f"wrong translation for {material}")
            require(document(jar, f"{parent}/{material}.json")["values"] == [f"gtceu:{item}"], f"wrong tag for {item}")
            model = f"item/material_sets/{icon_set}/{icon}"
            require(document(jar, f"{root}/items/{item}.json")["model"] == {
                "type": "minecraft:model",
                "model": f"gtceu:{model}",
                "tints": [{"type": "gtceu:material_tint", "layer": i} for i in range(2)],
            }, f"wrong model or tints for {item}")
            layers = [model, f"{model}_secondary"]
            if icon_set == "shiny":
                layers.append(f"{model}_overlay")  # Native untinted overlay.
            require(document(jar, f"{root}/models/{model}.json")["textures"] == {
                f"layer{i}": f"gtceu:{texture}" for i, texture in enumerate(layers)
            }, f"wrong textures for {model}")
            for texture in layers:
                require(jar.read(f"{root}/textures/{texture}.png").startswith(b"\x89PNG\r\n\x1a\n"),
                        f"bad texture {texture}")


def check_material_storage_assets(jar, root, lang):
    require(lang.get("tag_prefix.gtceu.ingot") == "%s Ingot"
            and lang.get("tag_prefix.gtceu.block") == "Block of %s", "wrong storage or ingot translation")
    tint = [{"type": "gtceu:material_tint", "layer": i} for i in range(2)]
    ingot = "item/material_sets/metallic/ingot"
    require(document(jar, f"{root}/items/bismuth_ingot.json")["model"] == {
        "type": "minecraft:model", "model": f"gtceu:{ingot}", "tints": tint,
    }, "wrong Bismuth ingot model or tints")
    require(document(jar, f"{root}/models/{ingot}.json")["textures"] == {
        f"layer{i}": f"gtceu:{ingot}{suffix}" for i, suffix in enumerate(("", "_secondary", "_overlay"))
    }, "wrong Bismuth ingot textures")
    models = ["block/material_sets/dull/block", "block/material_sets/dull/block_secondary"]
    require(document(jar, f"{root}/blockstates/bismuth_block.json") == {
        "multipart": [{"apply": {"model": f"gtceu:{model}"}} for model in models],
    }, "wrong Bismuth blockstate layers")
    require(document(jar, f"{root}/items/bismuth_block.json")["model"] == {
        "type": "minecraft:composite", "models": [
            {"type": "minecraft:model", "model": f"gtceu:{model}", "tints": tint[:i + 1]}
            for i, model in enumerate(models)
        ],
    }, "wrong Bismuth block item layers or tints")
    for model, parent in zip(models, ("all_0", "all")):
        require(document(jar, f"{root}/models/{model}.json") == {
            "parent": f"gtceu:block/cube/tinted/{parent}", "textures": {"all": f"gtceu:{model}"},
        }, f"wrong storage model {model}")
    for texture in (*models, ingot, f"{ingot}_secondary", f"{ingot}_overlay"):
        require(jar.read(f"{root}/textures/{texture}.png").startswith(b"\x89PNG\r\n\x1a\n"),
                f"bad storage or ingot texture {texture}")
    block = "gtceu:bismuth_block"
    loot = document(jar, "data/gtceu/loot_table/blocks/bismuth_block.json")
    require(loot["type"] == "minecraft:block" and loot["pools"] == [{
        "condition": {"type": "minecraft:survives_explosion"},
        "entries": [{"type": "minecraft:item", "name": block}], "rolls": 1,
    }], "wrong Bismuth self-drop loot")
    for tag, expected in {
        "c/tags/item/ingots/bismuth": {"gtceu:bismuth_ingot"},
        "c/tags/block/storage_blocks/bismuth": {block},
        "c/tags/item/storage_blocks/bismuth": {block},
    }.items():
        payload = document(jar, f"data/{tag}.json")
        values = payload["values"]
        require(not payload.get("replace", False) and len(values) == len(expected) and set(values) == expected,
                f"wrong storage or ingot tag: {tag}")


def check_solid_catalog_assets(jar, root):
    def tags(kind, path, expected):
        data = document(jar, f"data/c/tags/{kind}/{path}.json")
        require(not data.get("replace", False) and len(data["values"]) == len(expected)
                and all(value in data["values"] for value in expected), f"wrong {kind} tag c:{path}")

    variant_models = {
        "antimony": "shiny", "bismuth": "metallic", "gallium": "shiny", "indium": "shiny",
        "indium_gallium_phosphide": "dull", "tantalum": "metallic", "zinc": "metallic", "coke": "lignite",
    }
    hashes = json.loads((Path(__file__).resolve().parents[1] / "docs/neoforge-26.3-solid-catalog-textures.json").read_text())
    for path, digest in hashes.items():
        require(hashlib.sha256(jar.read(path)).hexdigest() == digest, f"unpinned texture {path}")

    def check_model_chain(path):
        model = document(jar, f"{root}/models/{path}.json")
        for texture in model["textures"].values():
            if texture.startswith("gtceu:"):
                require(f"{root}/textures/{texture[6:]}.png" in hashes, f"missing pinned layer {texture}")
        if model["parent"].startswith("gtceu:item/"):
            check_model_chain(model["parent"][6:])

    metals = variant_models.keys() - {"coke"}
    plates = {"gallium", "tantalum", "zinc", "indium_gallium_phosphide"}
    tint = [{"type": "gtceu:material_tint", "layer": index} for index in range(2)]
    for pattern, tag, icon, materials, optional in (
        ("{}_ingot", "ingots", "ingot", metals, False),
        ("{}_nugget", "nuggets", "nugget", metals, False),
        ("{}_plate", "plates", "plate", plates, False),
        ("double_{}_plate", "double_plates", "plate_double", plates, False),
        ("{}_foil", "foils", "foil", {"gallium", "tantalum", "zinc"}, False),
        ("fine_{}_wire", "fine_wires", "wire_fine", {"tantalum", "zinc"}, False),
        ("{}_rod", "rods", "rod", {"zinc"}, False),
        ("{}_ring", "rings", "ring", {"zinc"}, False),
        ("{}_gem", "gems", "gem", {"coke"}, False),
        ("chipped_{}_gem", "chipped_gems", "gem_chipped", {"coke"}, True),
        ("flawed_{}_gem", "flawed_gems", "gem_flawed", {"coke"}, True),
        ("flawless_{}_gem", "flawless_gems", "gem_flawless", {"coke"}, False),
        ("exquisite_{}_gem", "exquisite_gems", "gem_exquisite", {"coke"}, False),
        ("{}_dust", "dusts", "dust", variant_models, False),
        ("small_{}_dust", "small_dusts", "dust_small", variant_models, False),
        ("tiny_{}_dust", "tiny_dusts", "dust_tiny", variant_models, False),
    ):
        values = []
        for material in materials:
            name = pattern.format(material)
            value = f"gtceu:{name}"
            if optional:
                value = {"id": value, "required": False}
            tags("item", f"{tag}/{material}", [value])
            values.append(value)
            icon_set = variant_models[material]
            if icon_set == "metallic" and icon in {"foil", "wire_fine"}:
                icon_set = "dull"
            if material == "coke" and icon != "gem":
                icon_set = "rough" if icon.startswith("dust") else "dull"
            model = f"item/material_sets/{icon_set}/{icon}"
            require(document(jar, f"{root}/items/{name}.json")["model"] == {
                "type": "minecraft:model", "model": f"gtceu:{model}", "tints": tint,
            }, f"wrong model for {name}")
            check_model_chain(model)
        if not icon.startswith("dust"):
            tags("item", tag, values)

    blocks = [f"gtceu:{material}_block" for material in variant_models]
    tags("item", "storage_blocks", blocks)
    tags("block", "storage_blocks", blocks)
    for material, icon_set in variant_models.items():
        name = f"{material}_block"
        value = f"gtceu:{name}"
        tags("item", f"storage_blocks/{material}", [value])
        tags("block", f"storage_blocks/{material}", [value])
        if icon_set == "metallic":
            icon_set = "dull"
        models = [f"block/material_sets/{icon_set}/block{suffix}" for suffix in ("", "_secondary")]
        for path in models:
            check_model_chain(path)
        require(document(jar, f"{root}/blockstates/{name}.json") == {
            "multipart": [{"apply": {"model": f"gtceu:{path}"}} for path in models],
        }, f"wrong storage layers for {name}")
        require(document(jar, f"{root}/items/{name}.json")["model"] == {
            "type": "minecraft:composite", "models": [
                {"type": "minecraft:model", "model": f"gtceu:{path}", "tints": tint[:index + 1]}
                for index, path in enumerate(models)],
        }, f"wrong storage item layers for {name}")
        require(document(jar, f"data/gtceu/loot_table/blocks/{name}.json")["pools"] == [{
            "condition": {"type": "minecraft:survives_explosion"},
            "entries": [{"type": "minecraft:item", "name": value}], "rolls": 1,
        }], f"wrong storage loot for {name}")
    mining = document(jar, "data/minecraft/tags/block/mineable/pickaxe.json")["values"]
    require(set(mining) == set(blocks) | {"gtceu:lv_electric_furnace", "gtceu:lv_electrolyzer"}, "wrong pickaxe tag")
    for namespace, tier, materials in (
        ("neoforge", "wood", {"bismuth", "zinc", "indium_gallium_phosphide"}),
        ("minecraft", "stone", {"antimony", "gallium", "indium", "tantalum", "coke"}),
    ):
        data = document(jar, f"data/{namespace}/tags/block/needs_{tier}_tool.json")
        require(set(data["values"]) == {f"gtceu:{material}_block" for material in materials}, f"wrong {tier} tier tag")


def verify(path, peers):
    with zipfile.ZipFile(path) as main:
        names = entries(main, path)
        mods = tomllib.loads(main.read("META-INF/neoforge.mods.toml").decode())["mods"]
        require([mod["modId"] for mod in mods] == ["gtceu"], "incorrect main mod ID")
        require(not any(name.startswith(("com/gregtechceu/kc263test/", "data/kc263test/")) for name in names),
                "GameTest mod content leaked into production")
        require(not list(registrate_classes(main)), "Registrate classes are flattened into the parent")
        require("com/gregtechceu/gtceu/port/registrate/RubberWood.class" in names, "missing K&C registration slice")
        nested = document(main, META)["jars"]
        require(len(nested) == 1, "expected exactly one Jar-in-Jar dependency")
        dependency = nested[0]
        require(dependency["identifier"] == {"group": GROUP, "artifact": ARTIFACT}, "wrong nested library coordinate")
        require(dependency["version"]["artifactVersion"] == VERSION, "wrong nested Registrate artifact version")
        require(dependency["isObfuscated"] is False, "nested library must use the readable 26.3 namespace")
        embedded = dependency["path"]
        require(embedded == f"META-INF/jarjar/{GROUP}.{ARTIFACT}-{VERSION}.jar" and {n for n in names if n.endswith(".jar")} == {embedded},
                "unexpected nested JAR path or an undeclared nested dependency")
        binary = main.read(embedded)
        with zipfile.ZipFile(io.BytesIO(binary)) as library:
            lib_names = entries(library, embedded)
            manifest = library.read("META-INF/MANIFEST.MF").decode().splitlines()
            for attribute in ("FMLModType: GAMELIBRARY", "Automatic-Module-Name: com.tterrag.registrate", f"Implementation-Version: {VERSION}"):
                require(attribute in manifest, f"nested JAR missing {attribute}")
            require("META-INF/neoforge.mods.toml" not in lib_names, "nested library must not be a second NeoForge mod")
            require(not any(name.endswith(".jar") for name in lib_names), "unexpected transitive nested files")
            require({f"{PACKAGE}{name}.class" for name in ("Registrate", "AbstractRegistrate", "builders/BlockEntityBuilder", "builders/ItemBuilder")} <= lib_names,
                    "missing expected real Registrate core classes")
            classes = set(registrate_classes(library))
            require({name for name in lib_names if name.endswith(".class")} == classes, "non-Registrate classes in nested JAR")
            for name in classes:
                require(library.read(name)[:8] == b"\xca\xfe\xba\xbe\x00\x00\x00\x45", f"{name} is not a Java 25 class")
            require(hashlib.sha256(library.read("LICENSE")).hexdigest() == LICENSE_HASH and "SOURCE-NOTICE.md" in lib_names,
                    "missing original MPL-2.0 or source notice")
        check_assets(main)
    for peer in peers:
        with zipfile.ZipFile(peer) as jar:
            check_peer(jar, str(peer))
    print(f"N09 packaged assets, IDs (runtime checks separate), one Registrate GAMELIBRARY, and class boundaries verified: {path}")
    print(f"Nested SHA-256: {hashlib.sha256(binary).hexdigest()}; peer JARs checked: {len(peers)}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("artifact", type=Path)
    parser.add_argument("--peer", type=Path, action="append", default=[], help="reject a Registrate provider in this other installed JAR or its nested JARs")
    args = parser.parse_args()
    try:
        verify(args.artifact, args.peer)
    except (KeyError, OSError, ValueError, zipfile.BadZipFile) as error:
        parser.exit(1, f"N09 artifact contract failed: {error}\n")


if __name__ == "__main__":
    main()
