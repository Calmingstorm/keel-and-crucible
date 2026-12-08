"""K&C Fabric F08: copy only reviewed, resolvable 1.21.1 native tags."""

import argparse
from dataclasses import dataclass
from hashlib import sha256
import json
from pathlib import Path
import re
import shutil
import sys


ROOTS = ("src/main/resources", "src/generated/resources")
NAME = re.compile(r"[a-z0-9_.-]+")
READABLE_TAG_FOLDERS = {
    "block": "minecraft:block",
    "damage_type": "minecraft:damage_type",
    "entity_type": "minecraft:entity_type",
    "fluid": "minecraft:fluid",
    "item": "minecraft:item",
    "gtceu/tag_prefix": "gtceu:tag_prefix",
    "worldgen/biome": "minecraft:worldgen/biome",
}
SHA256 = re.compile(r"[0-9a-f]{64}")


class ProjectionError(ValueError):
    pass


def path_id(path):
    return all(NAME.fullmatch(p) and p not in {".", ".."} for p in path.split("/"))


def resource_id(text, *, unqualified=False):
    if not isinstance(text, str):
        raise ProjectionError(f"Invalid resource ID: {text!r}")
    ns, sep, path = text.partition(":")
    if not sep and unqualified:
        ns, path = "minecraft", ns
    if not NAME.fullmatch(ns) or ns in {".", ".."} or not path_id(path):
        raise ProjectionError(f"Invalid resource ID: {text!r}")
    return f"{ns}:{path}"


def unique_object(pairs):
    obj = {}
    for key, value in pairs:
        if key in obj:
            raise ProjectionError(f"Duplicate JSON key: {key!r}")
        obj[key] = value
    return obj


def read_json(data, source):
    try:
        return json.loads(data.decode("utf-8"), object_pairs_hook=unique_object)
    except ValueError as error:
        raise ProjectionError(f"{source}: {error}") from error


@dataclass(frozen=True)
class NativeTag:
    source: str
    relative: str
    registry: str
    tag: str
    raw: bytes

    @property
    def key(self):
        return self.registry, self.tag

    @property
    def digest(self):
        return sha256(self.raw).hexdigest()


def native_tags(repo):
    found = {}
    for root in ROOTS:
        base = repo / root
        if not base.is_dir():
            raise ProjectionError(f"Missing native resource root: {base}")
        for file in sorted(base.glob("data/*/tags/**/*")):
            relative = file.relative_to(base).as_posix()
            if any(p.is_symlink() for p in (file, *file.parents) if p.is_relative_to(repo)):
                raise ProjectionError(f"Symlink in native tag inventory: {file}")
            if file.is_dir():
                continue
            if not file.is_file() or file.suffix != ".json":
                raise ProjectionError(f"Unexpected file in native tag tree: {root}/{relative}")
            _, namespace, _, *parts = file.relative_to(base).parts
            folders = [f for f in READABLE_TAG_FOLDERS if "/".join(parts).startswith(f + "/")]
            if len(folders) != 1:
                raise ProjectionError(f"Unreviewed 1.21.1 registry tag folder: {root}/{relative}")
            folder = folders[0]
            tag = resource_id(f"{namespace}:{'/'.join(parts)[len(folder) + 1:-5]}")
            if relative in found:
                raise ProjectionError(f"Duplicate native resource: {found[relative].source} and {root}/{relative}")
            found[relative] = NativeTag(f"{root}/{relative}", relative, READABLE_TAG_FOLDERS[folder],
                                        tag, file.read_bytes())
    if not found:
        raise ProjectionError("Empty native tag inventory")
    return found


def inventory(tags):
    records = sorted(f"{t.source}  {t.digest}\n" for t in tags.values())
    return sha256("".join(records).encode("utf-8")).hexdigest()


def checked_profile(profile, tags):
    settings = read_json(profile.read_bytes(), profile)
    if (type(settings) is not dict or set(settings) != {"schema", "inventorySha256", "include", "defer"}
            or type(settings["schema"]) is not int or settings["schema"] != 1
            or not isinstance(settings["inventorySha256"], str)
            or not SHA256.fullmatch(settings["inventorySha256"])):
        raise ProjectionError(f"Malformed F08 tag profile: {profile}")
    actual = inventory(tags)
    if settings["inventorySha256"] != actual:
        raise ProjectionError(f"Native tag inventory drift: expected {settings['inventorySha256']}, got {actual}; "
                              "inspect `inventory` and review additions, changes, and removals before repinning")
    included = settings["include"]
    rules = settings["defer"]
    if type(included) is not dict or not included or type(rules) is not dict or not rules:
        raise ProjectionError("Profile must specify reviewed include paths and deferral rules")
    for path, reason in included.items():
        if path not in tags or not isinstance(reason, str) or not reason.strip():
            raise ProjectionError(f"Invalid include path or reason: {path}")
    for path, reason in rules.items():
        if (not isinstance(reason, str) or not reason.strip()
                or (path != "*" and path not in tags
                    and not (path.endswith("/**") and any(p.startswith(path[:-2]) for p in tags)))):
            raise ProjectionError(f"Invalid deferral path or reason: {path}")
        if path in included:
            raise ProjectionError(f"Tag is included and explicitly deferred: {path}")
    dispositions = []
    used = set()
    for path, tag in sorted(tags.items()):
        if path in included:
            action, reason = "include", included[path]
        else:
            matching = [rule for rule in rules if rule == "*" or rule == path
                        or (rule.endswith("/**") and path.startswith(rule[:-2]))]
            if not matching:
                raise ProjectionError(f"Missing explicit deferral for native tag {path}")
            most_specific = max(matching, key=len)
            used.add(most_specific)
            action, reason = "defer", rules[most_specific]
        dispositions.append({"source": tag.source, "registry": tag.registry, "tag": tag.tag,
                             "sha256": tag.digest, "action": action, "reason": reason})
    if unused := sorted(rules.keys() - used):
        raise ProjectionError(f"Unused deferral rules: {', '.join(unused)}")
    return [tags[p] for p in sorted(included)], dispositions


def read_index(path, column):
    lines = path.read_text(encoding="utf-8").splitlines()
    if not lines or lines[0] != f"registry\t{column}":
        raise ProjectionError(f"{path}: expected registry<TAB>{column} header")
    out = set()
    for line_number, line in enumerate(lines[1:], 2):
        try:
            registry, value = line.split("\t")
            entry = resource_id(registry), resource_id(value)
            if entry in out:
                raise ProjectionError(f"Duplicate {column}: {line!r}")
            out.add(entry)
        except ValueError as error:
            raise ProjectionError(f"{path}:{line_number}: {error}") from error
    return out


def tag_entries(tag):
    data = read_json(tag.raw, tag.source)
    if type(data) is not dict or type(data.get("values")) is not list:
        raise ProjectionError(f"{tag.source}: missing values list")
    if unsupported := sorted(data.keys() - {"values", "replace", "remove"}):
        raise ProjectionError(f"{tag.source}: unsupported tag fields {unsupported}; preserve or explicitly defer")
    if type(data.get("replace", False)) is not bool:
        raise ProjectionError(f"{tag.source}: replace must be boolean")
    for field in ("values", "remove"):
        entries = data.get(field, [])
        if type(entries) is not list:
            raise ProjectionError(f"{tag.source}: {field} must be a list")
        yield from field_entries(tag, entries, removal=field == "remove")


def field_entries(tag, entries, *, removal):
    for entry in entries:
        required = True
        if type(entry) is dict:
            if entry.keys() - {"id", "required"} or type(entry.get("required", True)) is not bool:
                raise ProjectionError(f"{tag.source}: malformed tag entry: {entry!r}")
            required = entry.get("required", True)
            entry = entry.get("id")
        if not isinstance(entry, str):
            raise ProjectionError(f"{tag.source}: malformed tag entry: {entry!r}")
        nested = entry.startswith("#")
        try:
            # The loader always treats removals as optional lookups.
            yield nested, resource_id(entry[1:] if nested else entry, unqualified=True), required and not removal
        except ProjectionError as error:
            raise ProjectionError(f"{tag.source}: {error}") from error


def check_references(selected, registries, external_tags):
    graph = {tag.key: set() for tag in selected}
    available_registries = {registry for registry, _ in registries}
    errors = []
    for tag in selected:
        if tag.registry not in available_registries:
            errors.append(f"{tag.source}: no verified entries for target registry {tag.registry}")
        for nested, value, required in tag_entries(tag):
            target = tag.registry, value  # A tag reference can never change registries.
            if nested and target in graph:
                graph[tag.key].add(target)
            elif required and target not in (external_tags if nested else registries):
                marker = "#" if nested else ""
                errors.append(f"{tag.source}: missing required {tag.registry} reference {marker}{value}")
            # Leave absent optional members as written. Only the runtime loader can see the
            # player's currently installed mods, pack stack, config, and next reload.
    if errors:
        raise ProjectionError("\n".join(errors))

    visiting, visited = set(), set()

    def visit(key):
        if key in visiting:
            raise ProjectionError(f"Cycle in projected tag dependencies: {key[0]} #{key[1]}")
        if key not in visited:
            visiting.add(key)
            for neighbor in sorted(graph[key]):
                visit(neighbor)
            visiting.remove(key)
            visited.add(key)

    for key in sorted(graph):
        visit(key)


def project(repo, profile, registries, out, tag_index=None, additional_entries=()):
    tags = native_tags(repo.resolve())
    selected, dispositions = checked_profile(profile, tags)
    registered = read_index(registries, "id")
    for entries in additional_entries:
        registered |= read_index(entries, "id")
    check_references(selected, registered, read_index(tag_index, "tag") if tag_index else set())
    # Never succeed with stale or unreviewed files; callers own the dedicated generated directory.
    out.parent.mkdir(parents=True, exist_ok=True)
    out.mkdir()
    try:
        for tag in selected:
            dest = out / tag.relative
            dest.parent.mkdir(parents=True, exist_ok=True)
            dest.write_bytes(tag.raw)
    except OSError:
        shutil.rmtree(out)
        raise
    return {"inventorySha256": inventory(tags), "included": len(selected),
            "deferred": len(tags) - len(selected), "files": dispositions}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    scan = commands.add_parser("inventory", help="print the full native inventory for review")
    generate = commands.add_parser("project", help="project the pinned and reviewed subset")
    for command in (scan, generate):
        command.add_argument("--repo", type=Path, required=True)
    generate.add_argument("--profile", type=Path, required=True)
    generate.add_argument("--registries", type=Path, required=True, help="registry<TAB>id TSV")
    generate.add_argument("--additional-entries", type=Path, action="append", default=[])
    generate.add_argument("--tag-index", type=Path, help="externally verified live registry<TAB>tag TSV")
    generate.add_argument("--out", type=Path, required=True, help="an absent, dedicated resource directory")
    args = parser.parse_args()
    try:
        if args.command == "inventory":
            tags = native_tags(args.repo.resolve())
            report = {"inventorySha256": inventory(tags),
                      "files": {tag.source: tag.digest for tag in tags.values()}}
        else:
            report = project(args.repo, args.profile, args.registries, args.out, args.tag_index, args.additional_entries)
    except (ProjectionError, OSError, UnicodeError) as error:
        print(f"F08 tag projection: {error}", file=sys.stderr)
        return 1
    print(json.dumps(report, indent=2, sort_keys=True))
    return 0


if __name__ == "__main__":
    sys.exit(main())
