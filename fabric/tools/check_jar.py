#!/usr/bin/env python3
"""Verify the F05 Fabric artifact without starting a JVM.

The named companion and Loom's client-only intermediary Minecraft JAR are
inputs, not release assets. The bootstrap profile is not a publication gate.
"""

import argparse
import csv
import hashlib
import json
from pathlib import Path
import re
import struct
import zipfile


ROOT = Path(__file__).resolve().parents[2]
MOD = "com.gregtechceu.gtceu.fabric"
MOD_PREFIX = "com/gregtechceu/gtceu/"
MINECRAFT = "1.21.1"
COMMON_CONFIG = "gtceu.fabric.mixins.json"
CLIENT_CONFIG = "gtceu.fabric.client.mixins.json"
WIDENER = "gtceu.fabric.accesswidener"
ENTRYPOINTS = {"main": f"{MOD}.GTFabric", "client": f"{MOD}.GTFabricClient"}
PROJECTED_CLASS = "com/gregtechceu/gtceu/api/block/property/GTBlockStateProperties"
BASE_ASSETS = {
    "assets/gtceu/lang/zh_cn.json", "assets/gtceu/font/monocraft.json",
    "assets/gtceu/font/include/monocraft.json", "assets/gtceu/font/include/mono_space.json",
    "assets/gtceu/textures/block/fluids/fluid.potion.png",
    "assets/gtceu/textures/block/fluids/fluid.potion.png.mcmeta",
}
FONT_SHEETS = {f"assets/gtceu/textures/font/{name}.png" for name in ("ascii_mono", "nonlatin_european_mono")}
FORGE = ("net/neoforged/", "net/minecraftforge/", "cpw/mods/")
CLIENT = ("net/minecraft/client/", "com/mojang/blaze3d/", "com/mojang/realmsclient/")
FIXTURE = re.compile(r"(?:^|/)[^/]*(?:gametests?|runtime[_-]?fixtures?)(?:[/.$_-]|$)", re.I)
CLASS_TEST = re.compile(r"(?:^|/)(?:test|tests|fixtures?)(?:/|$)|(?:Tests?|TestHelpers?)(?:\$|$)")
QUALIFIED = re.compile(r"[\w$]+(?:[/.][\w$]+)+")
MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;"
INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;"
AT = "Lorg/spongepowered/asm/mixin/injection/At;"

# Pinned Minecraft 1.21.1 named/intermediary mappings. ModelManager
# implements the reload method mapped under PreparableReloadListener.
FUTURE = "Ljava/util/concurrent/Executor;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"
HOOKS = {
    f"{MOD}.mixin.ReloadableServerResourcesMixin": (
        ("net/minecraft/server/ReloadableServerResources", "loadResources",
         "(Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/core/LayeredRegistryAccess;"
         "Lnet/minecraft/world/flag/FeatureFlagSet;Lnet/minecraft/commands/Commands$CommandSelection;I" + FUTURE),
        ("net/minecraft/class_5350", "method_29466",
         "(Lnet/minecraft/class_3300;Lnet/minecraft/class_7780;Lnet/minecraft/class_7699;"
         "Lnet/minecraft/class_2170$class_5364;I" + FUTURE),
    ),
    f"{MOD}.client.mixin.ModelManagerMixin": (
        ("net/minecraft/client/resources/model/ModelManager", "reload",
         "(Lnet/minecraft/server/packs/resources/PreparableReloadListener$PreparationBarrier;"
         "Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;"
         "Lnet/minecraft/util/profiling/ProfilerFiller;" + FUTURE),
        ("net/minecraft/class_1092", "method_25931",
         "(Lnet/minecraft/class_3302$class_4045;Lnet/minecraft/class_3300;Lnet/minecraft/class_3695;"
         "Lnet/minecraft/class_3695;" + FUTURE),
    ),
}


class CheckError(ValueError):
    pass


def require(condition, message):
    if not condition:
        raise CheckError(message)


class Reader:
    def __init__(self, data):
        self.data = data
        self.offset = 0

    def take(self, size):
        start = self.offset
        self.offset += size
        require(self.offset <= len(self.data), "truncated class data")
        return self.data[start:self.offset]

    def u1(self):
        return self.take(1)[0]

    def u2(self):
        return int.from_bytes(self.take(2), "big")

    def u4(self):
        return int.from_bytes(self.take(4), "big")

    def end(self):
        require(self.offset == len(self.data), "unexpected trailing class data")


class JavaClass:
    """Read constant-pool contents and class/method annotations (JVMS §4)."""

    def __init__(self, data):
        reader = Reader(data)
        require(reader.u4() == 0xCAFEBABE, "not a JVM class")
        reader.u2()  # minor version
        major = reader.u2()
        require(45 <= major <= 65, f"Java class version {major} is not supported by Java 21")
        count = reader.u2()
        self.pool = [None]
        while len(self.pool) < count:
            tag = reader.u1()
            if tag == 1:
                raw = reader.take(reader.u2()).replace(b"\xc0\x80", b"\0")
                value = raw.decode("utf-8", errors="surrogatepass")
            elif tag == 3:
                value = struct.unpack(">i", reader.take(4))[0]
            elif tag == 7:
                value = reader.u2()
            else:
                sizes = {4: 4, 5: 8, 6: 8, 8: 2, 9: 4, 10: 4, 11: 4, 12: 4,
                         15: 3, 16: 2, 17: 4, 18: 4, 19: 2, 20: 2}
                require(tag in sizes, f"unknown constant-pool tag {tag}")
                value = reader.take(sizes[tag])
            self.pool.append((tag, value))
            if tag in (5, 6):  # Long and Double occupy two slots.
                self.pool.append(None)
        require(len(self.pool) == count, "invalid constant-pool size")
        self.utf8 = [item[1] for item in self.pool if item is not None and item[0] == 1]
        self.flags = reader.u2()
        self.name = self.class_name(reader.u2())
        super_class = reader.u2()
        self.superclass = self.class_name(super_class) if super_class else None
        self.interfaces = {self.class_name(reader.u2()) for _ in range(reader.u2())}
        self.members(reader)  # fields
        self.methods = self.members(reader)
        self.annotations = self.attributes(reader)
        reader.end()

    def constant(self, index, tag):
        require(0 < index < len(self.pool) and self.pool[index] is not None
                and self.pool[index][0] == tag, f"invalid constant index {index} for tag {tag}")
        return self.pool[index][1]

    def text(self, index):
        return self.constant(index, 1)

    def class_name(self, index):
        return self.text(self.constant(index, 7))

    def members(self, reader):
        members = []
        for _ in range(reader.u2()):
            flags = reader.u2()
            name = self.text(reader.u2())
            desc = self.text(reader.u2())
            members.append((flags, name, desc, self.attributes(reader)))
        return members

    def attributes(self, reader):
        annotations = {}
        for _ in range(reader.u2()):
            name = self.text(reader.u2())
            data = reader.take(reader.u4())
            if name not in ("RuntimeVisibleAnnotations", "RuntimeInvisibleAnnotations"):
                continue
            attr = Reader(data)
            for _ in range(attr.u2()):
                kind, elements = self.annotation(attr)
                require(kind not in annotations, f"duplicate {kind} annotation")
                annotations[kind] = elements
            attr.end()
        return annotations

    def annotation(self, reader):
        kind = self.text(reader.u2())
        elements = {}
        for _ in range(reader.u2()):
            key = self.text(reader.u2())
            require(key not in elements, f"duplicate {kind} annotation field {key}")
            elements[key] = self.element(reader)
        return kind, elements

    def element(self, reader):
        tag = chr(reader.u1())
        if tag in "sc":
            value = self.text(reader.u2())
            return value if tag == "s" else ("class", value)
        if tag in "BCISZDFJ":
            return self.constant(reader.u2(), {"D": 6, "F": 4, "J": 5}.get(tag, 3))
        if tag == "e":
            return self.text(reader.u2()), self.text(reader.u2())
        if tag == "@":
            return self.annotation(reader)
        if tag == "[":
            return [self.element(reader) for _ in range(reader.u2())]
        raise CheckError(f"invalid annotation element tag {tag!r}")


def references(cls):
    """Read names in class/member descriptors, signatures and FQ strings.

    All of these (including annotation and invokedynamic references) eventually
    resolve to CONSTANT_Utf8 entries. Match whole names, not substrings.
    """
    for text in cls.utf8:
        for match in QUALIFIED.finditer(text):
            token = match.group().replace(".", "/")
            yield token
            if token.startswith("L"):
                yield token[1:]


def names(jar):
    seen, files = set(), set()
    for entry in jar.infolist():
        name = entry.orig_filename
        parts = name.removesuffix("/").split("/")
        require(all(p not in ("", ".", "..") for p in parts) and "\\" not in name and "\0" not in name,
                f"unsafe ZIP entry path: {name!r}")
        require(name not in seen, f"duplicate ZIP entry: {name}")
        seen.add(name)
        if not entry.is_dir():
            files.add(name)
    for name in seen:
        parts = name.removesuffix("/").split("/")
        require(not any("/".join(parts[:i]) in files for i in range(1, len(parts))),
                f"ZIP path traverses a file: {name}")
        require(not (name.endswith("/") and name[:-1] in files), f"ZIP path is file and directory: {name}")
    return files


def unique_object(pairs):
    result = {}
    for key, value in pairs:
        require(key not in result, f"duplicate JSON property: {key}")
        result[key] = value
    return result


def json_object(jar, path):
    try:
        value = json.loads(jar.read(path), object_pairs_hook=unique_object)
        require(isinstance(value, dict), "expected a JSON object")
    except (ValueError, KeyError) as exc:
        raise CheckError(f"{path}: {exc}") from exc
    return value


def main_manifest(jar):
    lines = []
    for line in jar.read("META-INF/MANIFEST.MF").decode("utf-8").splitlines():
        if not line:
            break
        if line.startswith(" "):
            require(lines, "invalid manifest continuation")
            lines[-1] += line[1:]
        else:
            lines.append(line)
    fields = {}
    for line in lines:
        key, sep, val = line.partition(": ")
        key = key.lower()
        require(sep and key not in fields, f"invalid/duplicate manifest header: {line!r}")
        fields[key] = val
    return fields


def metadata(jar, files, version):
    mod = json_object(jar, "fabric.mod.json")
    for key, expected in {"schemaVersion": 1, "id": "gtceu", "version": version, "environment": "*",
                          "accessWidener": WIDENER, "license": "LGPL-3.0-only"}.items():
        require(type(mod.get(key)) is type(expected) and mod[key] == expected,
                f"fabric.mod.json: {key} must be {expected!r}")
    require(mod.get("jars", []) == [], "fabric.mod.json declares nested jars; no dependencies are embedded in F05")
    require(mod.get("languageAdapters", {}) == {}, "unexpected language adapters in fabric.mod.json")
    deps = mod.get("depends")
    require(isinstance(deps, dict), "fabric.mod.json: depends must be an object")
    for key, expected in {"minecraft": MINECRAFT, "java": ">=21", "fabricloader": ">=0.16.14"}.items():
        require(deps.get(key) == expected, f"fabric.mod.json: depends.{key} must be {expected!r}")
    require(deps.get("fabric-api") in (">=0.116.19+1.21.1", ">=0.116.19"),
            "fabric.mod.json: depends.fabric-api must require >=0.116.19 (+1.21.1 if specified)")
    entrypoints = mod.get("entrypoints")
    require(isinstance(entrypoints, dict) and set(entrypoints) <= {"main", "client", "server"},
            "unexpected Fabric entrypoints (test and fixture entrypoints must not ship)")
    for side, expected in ENTRYPOINTS.items():
        require(isinstance(entrypoints.get(side), list) and expected in entrypoints[side],
                f"fabric.mod.json: missing {side} entrypoint {expected}")
    for side, entries in entrypoints.items():
        require(isinstance(entries, list) and entries and
                all(isinstance(x, str) and re.fullmatch(r"[\w$]+(?:\.[\w$]+)+", x) for x in entries),
                f"fabric.mod.json: invalid {side} entrypoints")
        require(len(entries) == len(set(entries)), f"fabric.mod.json: duplicate {side} entrypoint")
        for entry in entries:
            require(entry.replace(".", "/") + ".class" in files, f"missing {side} entrypoint class: {entry}")
    icons = mod.get("icon", {})
    require(isinstance(icons, (str, dict)), "fabric.mod.json: invalid icon")
    for icon in [icons] if isinstance(icons, str) else icons.values():
        require(isinstance(icon, str) and icon in files, f"fabric.mod.json: missing icon {icon!r}")
    return mod


def mixins(jar, files, mod):
    configs = mod.get("mixins")
    require(isinstance(configs, list), "fabric.mod.json: mixins must be an array")
    by_config = {}
    for entry in configs:
        if isinstance(entry, str):
            config, environment = entry, "*"
        else:
            require(isinstance(entry, dict), "invalid Fabric mixin config entry")
            config, environment = entry.get("config"), entry.get("environment", "*")
        require(isinstance(config, str) and config in files and config not in by_config,
                f"missing/duplicate mixin config: {config}")
        require(environment in ("*", "client", "server"), f"unknown {config} mixin environment: {environment}")
        by_config[config] = environment
    require(by_config.get(COMMON_CONFIG) == "*" and by_config.get(CLIENT_CONFIG) == "client",
            "fabric.mod.json must declare common mixins unconditionally and client mixins as client-only")
    require({p for p in files if p.endswith(".mixins.json")} <= by_config.keys(), "undeclared mixin config in JAR")

    sides = {"common": set(), "client": set()}
    hook_locations = dict(zip(HOOKS, (COMMON_CONFIG, CLIENT_CONFIG)))
    found_hooks = set()
    for name, environment in by_config.items():
        obj = json_object(jar, name)
        pkg = obj.get("package")
        require(isinstance(pkg, str) and bool(re.fullmatch(r"[\w$]+(?:\.[\w$]+)+", pkg)),
                f"{name}: invalid mixin package")
        require(obj.get("required") is True and obj.get("compatibilityLevel") == "JAVA_21",
                f"{name}: must be required and target JAVA_21")
        injectors = obj.get("injectors")
        require(isinstance(injectors, dict) and type(injectors.get("defaultRequire")) is int and
                injectors["defaultRequire"] == 1, f"{name}: injectors.defaultRequire must be 1")
        require(name not in hook_locations.values() or "plugin" not in obj,
                f"{name}: required F05 hooks must not be gated by a mixin plugin")
        for prop in ("refmap", "plugin"):
            if prop in obj:
                value = obj[prop]
                require(isinstance(value, str), f"{name}: invalid {prop}")
                if prop == "plugin":
                    internal = value.replace(".", "/")
                    sides["client" if environment == "client" else "common"].add(internal)
                    value = internal + ".class"
                require(value in files, f"{name}: missing {prop} {value}")
        for key in ("mixins", "client", "server"):
            entries = obj.get(key, [])
            require(isinstance(entries, list) and all(isinstance(x, str) and
                    re.fullmatch(r"[\w$]+(?:\.[\w$]+)*", x) for x in entries), f"{name}: invalid {key} list")
            require(not (entries and ((environment == "client" and key == "server") or
                                      (environment == "server" and key == "client"))),
                    f"{name}: unreachable {key} mixins")
            side = "client" if key == "client" or environment == "client" else "common"
            for entry in entries:
                qualified = f"{pkg}.{entry}"
                internal = qualified.replace(".", "/")
                require(internal + ".class" in files, f"{name}: missing mixin class {qualified}")
                require(all(internal not in listed for listed in sides.values()), f"duplicate mixin: {qualified}")
                sides[side].add(internal)
                if qualified in hook_locations:
                    require(name == hook_locations[qualified] and (name != COMMON_CONFIG or key == "mixins"),
                            f"required F05 hook {qualified} misplaced in {name}:{key}")
                    found_hooks.add(qualified)
    require(found_hooks == HOOKS.keys(), f"missing required F05 mixins: {sorted(HOOKS.keys() - found_hooks)}")
    return sides


def access_widener(jar, namespace):
    if namespace == "intermediary":
        crafting = "net/minecraft/class_9694"
        item_properties = ["net/minecraft/class_5272", "method_27879",
                           "(Lnet/minecraft/class_1792;Lnet/minecraft/class_2960;Lnet/minecraft/class_6395;)V"]
    else:
        crafting = "net/minecraft/world/item/crafting/CraftingInput"
        item_properties = ["net/minecraft/client/renderer/item/ItemProperties", "register",
                           "(Lnet/minecraft/world/item/Item;Lnet/minecraft/resources/ResourceLocation;"
                           "Lnet/minecraft/client/renderer/item/ClampedItemPropertyFunction;)V"]
    lines = [line.partition("#")[0].split() for line in jar.read(WIDENER).decode("utf-8").splitlines()]
    require([line for line in lines if line] == [["accessWidener", "v2", namespace],
            ["accessible", "method", crafting, "<init>", "(IILjava/util/List;)V"],
            ["accessible", "method", *item_properties]],
            f"{WIDENER}: expected only the {namespace} CraftingInput constructor and ItemProperties registration")


def hook_annotation(cls, expected):
    target, method, desc = expected
    mixin = cls.annotations.get(MIXIN, {})
    require(mixin.get("remap", 1) == 1, f"{cls.name}: @Mixin disables remapping")
    require((mixin.get("value") == [("class", f"L{target};")] and not mixin.get("targets")) or
            (mixin.get("targets") in ([target], [target.replace("/", ".")]) and not mixin.get("value")),
            f"{cls.name}: expected @Mixin on {target}")
    selectors = ([method], [method + desc], [f"L{target};{method}{desc}"])
    matches = [a[INJECT] for _, _, _, a in cls.methods if INJECT in a and a[INJECT].get("method") in selectors]
    require(len(matches) == 1, f"{cls.name}: expected exactly one @Inject selector for {target}#{method}")
    injection, = matches
    require(injection.get("at") == [(AT, {"value": "HEAD"})] and not injection.get("slice") and
            not injection.get("target") and injection.get("remap", 1) == 1 and
            all(injection.get(flag) == 1 for flag in ("require", "expect", "allow")),
            f"{cls.name}: expected a remapped HEAD injection with require=expect=allow=1")


def test_inventory(root, profile):
    resources, classes = set(), set()
    source_sets = [root / "src/test"]
    source_sets.extend(p for p in (root / "fabric/src").glob("*") if p.name not in ("main", "client"))
    for source_set in source_sets:
        res, java = source_set / "resources", source_set / "java"
        resources.update(p.relative_to(res).as_posix() for p in res.rglob("*") if p.is_file())
        classes.update(p.relative_to(java).with_suffix("").as_posix() for p in java.rglob("*.java"))
    # The test mod has its own Fabric metadata at the same path as production.
    # Validate production metadata structurally instead of banning that path.
    resources.discard("fabric.mod.json")
    return resources, classes


def forbidden_entry(name, test_resources):
    lower = name.lower()
    if name in test_resources or FIXTURE.search(name) or lower.startswith("net/calmingstorm/kcproof/"):
        return "test/runtime-fixture resource"
    if lower.endswith(".jar"):
        return "nested jar"
    if (lower in {"meta-inf/mods.toml", "meta-inf/neoforge.mods.toml", "meta-inf/accesstransformer.cfg",
                  "meta-inf/enum_extensions.json", "gtceu.mixins.json"} or lower.startswith(
                      ("meta-inf/jarjar/", "mixin_configs/", "data/neoforge/", "data/forge/", *FORGE)) or
            (lower.startswith("meta-inf/services/") and lower.removeprefix("meta-inf/services/")
             .replace(".", "/").startswith(FORGE)) or "neoforge" in lower.rsplit("/", 1)[-1]):
        return "Forge/NeoForge packaging"
    if lower.endswith(".class") and lower.startswith(("meta-inf/", "assets/", "data/")):
        return "class outside classpath root (including multi-release overrides)"
    if lower.endswith(".accesswidener") and name != WIDENER:
        return "extra access widener"
    return None


def classfiles(jar, files, test_classes):
    classes = {}
    for path in sorted(name for name in files if name.endswith(".class")):
        try:
            cls = JavaClass(jar.read(path))
            require(cls.name + ".class" == path, f"internal JVM class name is {cls.name}")
            require(not CLASS_TEST.search(cls.name) and cls.name.split("$", 1)[0] not in test_classes,
                    "test/runtime-fixture class")
            require(not cls.name.startswith(("net/minecraft/", *FORGE)), "bundled loader or Minecraft class")
            for reference in references(cls):
                require(not reference.startswith(FORGE), f"references Forge/NeoForge class {reference}")
                require(not reference.startswith(("net/minecraft/gametest/", "net/fabricmc/fabric/api/gametest/",
                                                  "org/junit/", "net/calmingstorm/kcproof/")) and
                        not FIXTURE.search(reference), f"references test/runtime-fixture class {reference}")
                require(reference.split("$", 1)[0] not in test_classes, f"references test class {reference}")
        except (ValueError, RecursionError) as exc:
            raise CheckError(f"{path}: {exc}") from exc
        classes[cls.name] = cls
    return classes


def check_client_links(classes, mod, mixin_sides, client_output, minecraft_client):
    entrypoints = mod["entrypoints"]
    client_entry = {name.replace(".", "/") for name in entrypoints["client"]}
    declared_client = client_output | client_entry | mixin_sides["client"]
    require(client_output <= classes.keys(), f"missing client source-set classes: {sorted(client_output - classes.keys())}")
    explicit_common = mixin_sides["common"] | {name.replace(".", "/") for side in ("main", "server")
                                               for name in entrypoints.get(side, [])} | {PROJECTED_CLASS}
    env = "Lnet/fabricmc/api/Environment;"
    client_env = ("Lnet/fabricmc/api/EnvType;", "CLIENT")
    owned_client = declared_client | {c.name for c in classes.values() if "client" in c.name.split("/")[:-1]
                                      or c.annotations.get(env, {}).get("value") == client_env}
    client = {name for name in classes if name in owned_client or name.split("$", 1)[0] in owned_client}
    require(not (explicit_common & client), f"client-owned class declared common: {sorted(explicit_common & client)}")
    interfaces = {"main": "ModInitializer", "client": "ClientModInitializer", "server": "DedicatedServerModInitializer"}
    for side, values in entrypoints.items():
        for value in values:
            cls = classes[value.replace(".", "/")]
            require(not (cls.flags & 0x0600) and f"net/fabricmc/api/{interfaces[side]}" in cls.interfaces,
                    f"{value} must be a concrete Fabric {interfaces[side]}")
    for name, cls in classes.items():
        if name in client:
            continue
        for reference in references(cls):
            client_package = (reference.startswith((MOD_PREFIX, "net/fabricmc/fabric/")) and
                              "client" in reference.split("/")[:-1])
            require(not (client_package or reference.startswith(CLIENT) or reference in minecraft_client or
                         reference in client or reference.split("$", 1)[0] in client),
                    f"common class {name} references client-only class {reference}")
    return client


def check_jar(jar, namespace, version, test_resources, test_classes, client_output, minecraft_client):
    files = names(jar)
    for name in sorted(files):
        reason = forbidden_entry(name, test_resources)
        require(reason is None, f"{reason} in JAR: {name}")
    if namespace == "intermediary":
        manifest = main_manifest(jar)
        require(manifest.get("fabric-mapping-namespace") == "intermediary" and
                manifest.get("fabric-minecraft-version") == MINECRAFT,
                "expected a Loom-remapped intermediary 1.21.1 JAR")
    mod = metadata(jar, files, version)
    sides = mixins(jar, files, mod)
    access_widener(jar, namespace)
    classes = classfiles(jar, files, test_classes)
    require(PROJECTED_CLASS in classes, f"missing projected {PROJECTED_CLASS}.class")
    for hook, targets in HOOKS.items():
        hook_annotation(classes[hook.replace(".", "/")], targets[namespace == "intermediary"])
    clients = check_client_links(classes, mod, sides, client_output, minecraft_client)
    return files, classes.keys(), clients, mod


def check_release_assets(jar, files, profile, root=ROOT):
    notice = (root / "NOTICE").read_text(encoding="utf-8")
    legal = {"NOTICE", "LICENSE", "COPYING"}
    texts = {p.relative_to(root).as_posix() for p in (root / "licenses").rglob("*") if p.is_file()}
    require(texts and texts == {p for p in files if p.startswith("licenses/")},
            "packaged third-party license inventory differs from the source tree")
    legal |= texts | set(re.findall(r"`((?:licenses/|assets/)[^`]+\.txt)`", notice))
    for name in sorted(legal | BASE_ASSETS):
        source = root / "src/main/resources" / name if name.startswith("assets/") else root / name
        require(name in files, f"missing required {'license/notice' if name in legal else 'resource'}: {name}")
        require(jar.read(name) == source.read_bytes(), f"incorrect license, notice or resource bytes at {name}")

    replacements, retired = set(), set()
    with (root / "docs/art/replaced.tsv").open(encoding="utf-8", newline="") as stream:
        rows = csv.DictReader(stream, delimiter="\t")
        require(rows.fieldnames == ["jar_path", "retired_sha256"], "invalid art replacement inventory header")
        for row in rows:
            name, digest = row["jar_path"], row["retired_sha256"]
            require(None not in row and name and name.startswith("assets/") and "\\" not in name and
                    not {"", ".", ".."}.intersection(name.split("/")) and name not in replacements and
                    digest and re.fullmatch(r"[0-9a-f]{64}", digest), f"invalid/duplicate art inventory row: {row}")
            replacements.add(name)
            retired.add(digest)
    require(FONT_SHEETS <= replacements, "Monocraft bitmap sheets must be covered by the replacement inventory")
    missing = (replacements if profile == "full" else FONT_SHEETS) - files
    require(not missing,
            f"{profile} profile: missing {len(missing)} audited replacement assets: {', '.join(sorted(missing)[:5])}")
    for name in sorted(p for p in files if p.startswith("assets/")):
        content = jar.read(name)
        require(hashlib.sha256(content).hexdigest() not in retired, f"retired asset bytes packaged at {name}")
        if name in replacements:
            require(content == (root / "src/main/resources" / name).read_bytes(),
                    f"incorrect audited replacement packaged at {name}")
    return len(replacements & files), len(replacements)


def client_minecraft(path):
    with zipfile.ZipFile(path) as jar:
        classes = {p[:-6] for p in names(jar) if p.endswith(".class")}
    require("net/minecraft/class_1092" in classes and classes.isdisjoint(
            {"net/minecraft/class_5350", "net/minecraft/class_9694"}),
            f"{path}: expected Loom's client-only intermediary Minecraft 1.21.1 JAR, not named or merged")
    return classes


def client_classes(paths):
    classes = set()
    for path in paths:
        require(path.is_dir(), f"not a client classes directory: {path}")
        classes.update(p.relative_to(path).with_suffix("").as_posix() for p in path.rglob("*.class"))
    require(not paths or classes, "the supplied client classes directories contain no .class files")
    return classes


def verify(remapped_path, named_path, minecraft_path, client_paths, profile, root=ROOT):
    match = re.search(r"^mod_version\s*=\s*(\S+)\s*$", (root / "gradle.properties").read_text(encoding="utf-8"), re.M)
    require(match, "missing mod_version in root gradle.properties")
    version = match[1]
    expected = f"keel-and-crucible-fabric-{MINECRAFT}-{version}.jar"
    require(remapped_path.name == expected, f"release JAR must be named {expected}")
    require(remapped_path.resolve() != named_path.resolve(), "the named and remapped JAR must be distinct")
    test_resources, test_classes = test_inventory(root, profile)
    inventory = client_classes(client_paths)
    minecraft_client = client_minecraft(minecraft_path)
    checked = []
    for path, namespace in ((remapped_path, "intermediary"), (named_path, "named")):
        try:
            with zipfile.ZipFile(path) as jar:
                result = check_jar(jar, namespace, version, test_resources, test_classes, inventory, minecraft_client)
                if namespace == "intermediary":
                    assets = check_release_assets(jar, result[0], profile, root)
                checked.append(result)
        except (ValueError, KeyError, OSError, zipfile.BadZipFile) as exc:
            raise CheckError(f"{path}: {exc}") from exc
    _, remapped_classes, remapped_clients, remapped_mod = checked[0]
    _, named_classes, named_clients, named_mod = checked[1]
    require(named_classes == remapped_classes and named_mod == remapped_mod and named_clients == remapped_clients,
            "named companion and remapped JAR disagree on class inventory, ownership or Fabric metadata")
    return (len(remapped_classes) - len(remapped_clients), len(remapped_clients)), assets


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("remapped_jar", type=Path)
    parser.add_argument("--named-jar", required=True, type=Path, help="Loom's named jar task output")
    parser.add_argument("--minecraft-client-jar", required=True, type=Path,
                        help="Loom's minecraft-clientonly-intermediary 1.21.1 JAR")
    parser.add_argument("--client-classes", action="append", type=Path, default=[], metavar="DIR",
                        help="client source-set class output directory (repeatable)")
    parser.add_argument("--profile", choices=("bootstrap", "full"), default="bootstrap",
                        help="full requires all audited replacement assets; bootstrap is not a publication gate")
    args = parser.parse_args(argv)
    try:
        (common, client), (present, total) = verify(args.remapped_jar, args.named_jar, args.minecraft_client_jar,
                                                   args.client_classes, args.profile)
    except (ValueError, OSError, KeyError, zipfile.BadZipFile) as exc:
        parser.exit(1, f"JAR check failed: {exc}\n")
    print(f"Verified Fabric metadata, access widener, two required injections, {common} common and {client} client"
          " classes in named and intermediary JARs")
    print(f"Verified license/notice bytes, {present}/{total} audited replacement assets and no retired bytes"
          f" ({args.profile} profile)")


if __name__ == "__main__":
    main()
