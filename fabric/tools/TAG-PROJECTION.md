# Fabric 1.21.1 F08 tag projection

This is a partial migration of generated tag resources, not a registry migration or a parity claim. The reviewed
profile copies four native files byte-for-byte. `project` accounts for all 198 native files: four included,
194 deferred with explicit reasons. The profile, TSVs, JSON report, and test/probe packs are not game resources.

| Registry | Tag | Membership in an optional-dependencies-absent run |
| --- | --- | --- |
| `minecraft:entity_type` | `c:iron_golems` | `minecraft:iron_golem` |
| `minecraft:entity_type` | `c:spiders` | `minecraft:spider`, `minecraft:cave_spider` (in that order) |
| `minecraft:block` | `gtceu:cleanroom_floors` | Present, empty; a real reload with the probe pack adds `minecraft:stone` through `#elevatorid:elevators`; removing the probe and reloading restores an empty set |
| `minecraft:block` | `gtceu:charcoal_pile_igniter_walls` | 27 members in native order; excludes `minecraft:moss_block`, `minecraft:mud` and `minecraft:muddy_mangrove_roots` from `#minecraft:dirt` |

## Build integration

From `fabric/`, use a fresh, dedicated output location:

```sh
python3 tools/project_tags.py project --repo .. --profile tools/f08-tags.json \
  --registries tools/f08-vanilla-registries.tsv --tag-index tools/f08-external-tags.tsv \
  --additional-entries tools/f08-potion-registries.tsv \
  --out build/generated/f08-tags
```

Register an `Exec` task that depends on Python 3, declares this output directory, and always checks the profile
against the working tree (no up-to-date or build-cache shortcut unless every source/input is tracked correctly).
Delete **only** that dedicated generated directory before the task reruns. Point main resources at the task's generated
directory and make `processResources` depend on its provider. Do not copy `../src/generated/resources` wholesale or
filter native tags after `processResources`; a duplicate or stale resource should fail the build, not win a merge.
If archiving the stdout JSON, place it beside the directory, not inside it. In the resource and JAR checks, require the
five expected paths and verify their bytes against the native files; make sure test-only data does not leak into the JAR.

The `registry<TAB>id` TSV is an availability input, not an instruction to register anything. Even tags with no required
members need a witnessed target registry. The production bootstrap contract includes three fixed `EntityType`
IDs, vanilla stone and dirt path, and the two potion fluid holders declared by `PotionFluid`.
It does not depend on booting the artifact being built.
Corroborate those rows against the bound registry entries in the actual Fabric snapshot, not just strings found in
class files or tags. Replay the same command with `--registries /absolute/evidence/fabric/cold-bound-entries.tsv`
and a different `--out` directory, omitting `--additional-entries`; the five resource bytes and paths must be
identical. Directly check that the live index contains **every** row of both tracked TSVs, since projection only
needs one witness per target registry.
If adding real KC members to a later profile, use a reviewed
contract tied to the implemented registration code and confirm every row live; never derive it from the required IDs
in the tag JSON. Optional `--tag-index` accepts UTF-8 `registry<TAB>tag` rows for required **external** tags already
verified as loaded in the same registry and pack environment. `f08-external-tags.tsv` supplies the four required
charcoal tag dependencies: Fabric API convention tag `c:sands` and vanilla `minecraft:dirt`, `minecraft:sand` and
`minecraft:terracotta`. Compare their live ordered members on both loaders, not just the tag keys.

## Review and runtime evidence

- Run `PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s tools -p test_project_tags.py -v` from `fabric/`.
- Use `project_tags.py inventory --repo ..` to enumerate sources and SHA-256s. Review changes to each source, including
  deleted and added files, before updating the inventory pin. It hashes the sorted repository-relative source paths,
  two spaces, raw-file SHA-256s and LF separators. An edited, added or deleted tag fails closed before output exists.
- Use `tools/f08-tag-scope.tsv` as the snapshot **scope**, not as an index of tags already observed. Capture bound
  entries, active pack IDs and loaded mod IDs on both loaders. `elevatorid`, `enderio`, `rftoolsutility` and
  `travelanchors` must be absent for the cleanroom test. Prove that the empty tag exists at cold boot; a missing key
  does not pass. Compare complete member lists in order for the scoped tags.
- In a disposable world, enable a test-only pack with `data/elevatorid/tags/block/elevators.json` containing
  `{"replace":true,"values":["minecraft:stone"]}`. Wait for the server's real data reload to finish, then take the
  next bound-holder snapshot. Disable the pack, reload again, and capture the restored state. Never write a fake
  `elevatorid` registry entry or put the probe data in the shipped mod. The full registry/tag diff still reports
  gaps outside this slice, even if all five scoped tags match.

## Semantics and ownership

Minecraft 1.21.1 resolves singular paths such as `data/<namespace>/tags/block/...` and
`data/<namespace>/tags/entity_type/...`. A nested `#id` resolves in the enclosing registry, not in a shared namespace.
Bare entries and objects lacking `required` are required. An unresolvable required reference can prevent the whole tag
from binding; the projector rejects it rather than weakening the entry. Objects with `required:false` remain in the
output whether present or absent in the current configuration. Only Minecraft resolves them at startup and again at
reload. The projector preserves `replace`, order, paths, namespace, nested entries and all bytes. It does not flatten a
tag or simulate pack-stack loading. NeoForge's Curios namespace tags are not intrinsically conditional on Curios being
loaded; they are deferred here because the integration and its required item holders are outside this slice.

The Fabric `TagLoader` mixin implements NeoForge 21.1.248 `remove` against the actual pack stack. Each definition
adds its `values`, then applies optional removals. Nested removals participate in Minecraft's dependency sorter.
Later definitions can re-add a member at the end of the ordered set; `replace` discards all earlier operations.
Fabric API's `fabric:remove` uses the same per-definition stream, after `remove` if both fields are present. This
avoids its separate pack-ID regrouping retaining removals from lower, replaced definitions. No native tag source in
this inventory contains loader conditions. Selecting any condition field or another unsupported field fails rather than
silently treating a conditional definition as unconditional. `TagLoaderMixin` and `MixinHelpers.generateGTDynamicTags`
also inject native material, mining, armor and fluid tags (with config and optional-mod branches) at runtime. Copying
generated JSON does not recreate those behaviors or validate tag consumers.

**F08** owns registry/holder availability and the scoped bind/reload evidence. **F11** owns the wider generated
data/tag migration, remaining loader-specific semantics, recipe/condition serializers,
loader-specific convention aliases and consumer validation, and broader real pack reload tests. Dynamic tag producers
must follow their actual material/fluid/tool registrations and lifecycle owners. Neither namespace substitution nor
build-time availability filtering is a stand-in for those ports.
