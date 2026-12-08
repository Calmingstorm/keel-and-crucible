"""Validate the Neon resources in both an artifact and clean datagen output."""

import hashlib
import json


GAS_TEXTURE = "assets/gtceu/textures/block/material_sets/dull/gas.png"
GAS_SHA256 = "06b9179d62d3f0702eb168c141b1d10273ce8d5b5f427f716d8c464953058295"


def check_neon_client(read, names):
    model = json.loads(read("assets/gtceu/items/neon_bucket.json"))["model"]
    if model != {
        "type": "neoforge:fluid_container",
        "apply_fluid_luminosity": False,
        "cover_is_mask": False,
        "flip_gas": True,
        "fluid": "gtceu:neon",
        "textures": {"base": "minecraft:item/bucket", "fluid": "neoforge:item/mask/bucket_fluid_drip"},
    }:
        raise ValueError("Neon bucket must use the native, non-emissive gas drip model")
    for locale, neon, gas, bucket in (
        ("en_us", "Neon", "%s Gas", "%s Bucket"),
        ("en_ud", "uoǝN", "sɐ⅁ %1$s", "ʇǝʞɔnᗺ %1$s"),
    ):
        lang = json.loads(read(f"assets/gtceu/lang/{locale}.json"))
        expected = {"material.gtceu.neon": neon, "gtceu.fluid.gas_generic": gas, "item.gtceu.bucket": bucket}
        if any(lang.get(key) != value for key, value in expected.items()):
            raise ValueError(f"Wrong Neon, gas or bucket translation in {locale}")
    for fluid in ("neon", "flowing_neon"):
        if f"assets/gtceu/blockstates/{fluid}.json" in names:
            raise ValueError(f"Unexpected blockstate for non-placeable gtceu:{fluid}")


def check_neon_server(read):
    for name in ("neon", "gaseous"):
        tag = json.loads(read(f"data/c/tags/fluid/{name}.json"))
        values = tag.get("values", [])
        if tag.get("replace", False) is not False or "gtceu:neon" not in values or "gtceu:flowing_neon" in values \
                or (name == "neon" and values != ["gtceu:neon"]):
            raise ValueError(f"c:{name} must append the Neon source, not flowing Neon")


def check_neon_packaged_texture(read):
    if hashlib.sha256(read(GAS_TEXTURE)).hexdigest() != GAS_SHA256:
        raise ValueError("Packaged gas sprite differs from pinned main (35b1af9b5)")
