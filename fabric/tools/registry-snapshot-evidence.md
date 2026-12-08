# F08 live registry and tag evidence

The snapshot initializer is only present in the Fabric GameTest mod and only runs when `f08SnapshotDir` is supplied. It does not register mock `gtceu` entries. Use the supplied tag scope so foreign-namespace tags with vanilla-only or no members are observed too. The existing F06 GameTest fixtures are outside the snapshot namespace and are not treated as product entries.

The independent potion slice uses `python3 tools/verify_potion_snapshots.py --fabric <capture> --native <capture>`.
It expects real bound `gtceu:potion` and `gtceu:flowing_potion` in native registry order, exact `c:potion`
membership in the opposite order, and stable raw IDs on each loader across cold, reload and restored.
It reports cross-loader raw IDs without rewriting them. The broad comparator still includes all missing material fluids.

For the LV Compressor slice, run `python3 tools/verify_lv_compressor_snapshots.py --fabric <capture> --native <capture>`.
It requires the bound LV machine definition, block, item, block entity type, loot table, and shared compressor recipe type and serializer
in all three phases. With default native config, the LV block appears exactly once in both
`gtceu:mineable/pickaxe_or_wrench` and `c:mineable/wrench`, and in no other observed tag. These are live dynamic
memberships from K10's `native-symmetric` capture; `MixinHelpers` also supplies the native single-item block loot
at runtime, rather than checking in a loot JSON. This check does not compare whole mining tags or cross-loader raw IDs.
`tools/verify_steam_compressor_snapshots.py` performs the corresponding check for the LP definition and its steam dependencies.

Coordinate the JVM slot, use Java 21, and check the `available` column of `free -g` first (do not start below 8 GB). Run in `fabric/`, with a fresh evidence directory **outside** `build/run/gameTest` (Loom clears that disposable world):

```sh
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64
export PATH="$JAVA_HOME/bin:$PATH"
free -g
flock -w 14400 /tmp/kc-jvm.lock2 ./gradlew --no-daemon --max-workers=4 clean verifyGameTests \
  -Pf08SnapshotDir=/absolute/evidence/fabric
```

`cold.json` is captured at `SERVER_STARTED`. On the first server tick the collector adds a temporary datapack to this disposable world, calls `MinecraftServer.reloadResources`, and captures `reload.json` after its future completes successfully. The pack defines `#gtceu:f08_reload_probe` (item, `minecraft:stick`) and `#elevatorid:elevators` (block, `minecraft:stone`). A second successful reload drops the probe pack and writes `restored.json`. These snapshots share the same run ID. The actual `gtceu:cleanroom_floors` tag is never written by the probe; the expected transition, if the real optional reference is loaded, is present-empty, stone, then present-empty. A named set may remain present after pack removal. The collector records that, rather than resetting holders or synthesizing empty tags.

Schema 1 observes GTCEu-owned registries (all entries/tags), GTCEu entries in other registries, tags owned by or containing GTCEu keys, and the explicit `registry<TAB>tag` scope (`-Pf08TagScope` defaults to `tools/f08-tag-scope.tsv`). It reads live built-in, server, and resource-reloadable registries, preferring the latter view for duplicate registry keys. Registries and tag names are emitted deterministically by key. Entry order, raw numeric IDs, holder ownership/key/value binding, and all tag member order come from the runtime. A missing tag is distinct from a present-empty tag. Separate `*-bound-entries.tsv` files (`registry<TAB>id`) include bound registry entries and scoped member holders whose live identity matches the registry's holder lookup. `-Pf08EntryScope` defaults to `tools/f08-vanilla-registries.tsv`; witnessed entries are also included in the JSON for a symmetric comparison. Each candidate is looked up and verified live even if it is not a current tag member, and unknown or unbound candidates are not written to the TSV.

Compare against a NeoForge run using the same scope and probe pack. Pair comparisons use the same phase; same-run transitions are reported separately. The report records loaded mods, selected packs and available feature-flag observations without treating the metadata as identical. The Fabric vanilla GameTest server loads experimental feature flags that a default dedicated world does not. Preserve and disclose this configuration difference when comparing against a default NeoForge dedicated server.

```sh
python3 tools/diff_registry_snapshots.py \
  --fabric /absolute/evidence/fabric --native /absolute/evidence/native \
  --require-restored --require-cleanroom --out /absolute/evidence/pair-diff.json
```

The comparator exits `0` for parity of the captured scope, `1` for discrepancies (including present optional mods, missing probe evidence, or unbound holders), and `2` for missing/invalid evidence. A known production gap remains a discrepancy. The probe is required by default; `--no-reload-probe` is only for diagnosing old captures. To enforce an additional absent mod, pass `--optional-mod ID`. Keep the original snapshots and server logs with the report.

For the explicitly implemented slice, `python3 tools/verify_registry_snapshot_scope.py --fabric /absolute/evidence/fabric --native /absolute/evidence/native` requires six nonempty registries with exact entry lists, raw IDs and holders, and the seven static `GTArmorMaterials` entries under the same checks. It permits only the three named native-only material-generated armor entries (`gtceu:titanium`, `gtceu:bronze`, `gtceu:steel`); they remain discrepancies in the broad report. The scoped verifier also requires five exact live tag lists and the Fabric bound vanilla witnesses across all phases. Ordinary `verifyGameTests` asserts the live tags without the opt-in probe.
