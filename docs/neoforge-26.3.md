# NeoForge 26.3 integration branch

This is the root Keel & Crucible project on Java 25, Gradle 9.9.1,
ModDevGradle 2.0.149 and NeoForge 26.3.0.119. It is **not a playable build**.
Do not install it over any GTCEu/K&C instance or load an existing world. It
uses the real `gtceu` identity, and unported content is not registered.

## Boundary

- `gradle/26.3-main-java.txt` is an exact allowlist into the original
  `src/main/java` tree or, for entries prefixed with `26.3:`, the replacement
  `src/26.3/java` tree. A Java path can be selected from only one root, so a
  same-name 26.3 port leaves the original source intact and uncompiled.
  GTCEu owns the loader entry point, and the 26.3 CommonProxy starts only the
  active integration slices. GTRegistration uses the native GT element and
  icon-set declarations and their real holders. The order hook places the
  registered GT keys ahead of the untouched 26.3 order. Material-dependent
  content is still a narrow slice; see below.
- Only `src/26.3/resources` and the original icon are packaged as runtime
  resources. The former configs, enum extensions, generated data, Parchment,
  injected interfaces, refmap assumptions, optional integrations, and
  legacy datagen/publishing/release wiring are inactive. Original sources
  and assets remain as migration inventory; the old Gradle scripts not
  applied by `build.gradle` are references, not supported tasks on this line.
- The active named AT is validated by MDG. The required Mixin configuration
  comes only from FML metadata; there is no duplicate manifest declaration
  and no mapping/remap or refmap step. Both transformations are exercised by
  the dedicated bootstrap GameTest. Neither result covers the inactive ATs
  or mixins.
- `src/gameTest` is a separate FML test mod (`kc263test`), in a different Java
  package and excluded from the distribution JAR. `src/test` remains the
  legacy GameTest migration inventory, not an active Gradle input. Use
  `src/unitTest` for ordinary unit tests when they are ported.

## Check

The local helper uses the campaign host's Java 25 (or `JAVA25_HOME` if
set) regardless of the default Java in your shell:

```sh
bash tools/locked-gradle-263.sh --no-build-cache clean build verifyGameTests
```

The helper acquires `/tmp/kc-jvm.lock2` by default (override with
`KC_JVM_LOCK=/tmp/kc-jvm.lock` for lanes 2/4) and checks available memory during
the run. The GameTest process uses a disposable world and does not open a
network listener. The default selection is `kc263test:bootstrap`; pass
`-PgameTestId=kc263test:<id>` for a different registered test. Verification
rejects missing, stale, extra and nonpassing cases rather than trusting
Gradle's exit status alone. The bootstrap test also checks the order of the
actual loader events, native element/icon-set holder binding, and a same-path
element owned by the separate `kc263test` mod. CI runs on the internal `server-2` runner only
for pull requests from this repository.

For a cold production-JAR smoke on Linux, install the pinned official
NeoForge server in a clean directory (no mods) and run:

```sh
bash tools/smoke-263-packaged.sh /path/to/server-template build/libs/*-port.jar /path/to/new-evidence-directory '' /path/to/configuration-neoforge-4.1.5+26.3.jar
```

The harness runs the packaged mods, not the dev classpath or test mod.
It creates a fresh world in a loopback-only network namespace, records the
listener and bootstrap marker, shuts the server down, and removes its world.

## N23: Configuration and ModularUI runtimes

Both physical sides require [Configuration 4.1.5 for NeoForge 26.3](https://modrinth.com/mod/configuration/version/fk2c4evL).
Install it separately. The official descriptor declares MIT, but the matched
source and JAR have no original copyright/permission notice; the port does not
redistribute either. K&C still loads `config/gtceu.yaml` with its original keys,
defaults, and synchronized-field scope. In particular the FE converter blocks
remain opt-in. Settings for unported consumers can be saved but do not activate
those consumers; the config integration does not port the loot hook, bloom
listener, or language generator.

K&C nests one NeoForge 26.3 build of brachy's ModularUI Modern. The LGPL source,
original notices and build are in `modularui-26.3/`. EvalEx 3.6.0 is a non-mod
Jar-in-Jar dependency of ModularUI alone. `verifyRuntimeLibraries` checks
those archive boundaries and the split standalone/source artifacts. A standalone
ModularUI with the exact supported mod version can replace the nested library.
Other ports or versions with the same mod ID are not compatible. This row
does not activate K&C machine screens or ModularUI's optional integrations.

## N10a: registry foundation slice

The material registry closes to new entries, verifies the live declarations,
posts `PostMaterialEvent`, and verifies again before native registry freeze.
The original Sodium declaration proved that the real `dust` prefix generates
its item. `item_material` stores a namespaced registry key
on disk and a synchronized registry ID on the wire. The test deliberately adds
it to a stick to exercise transport; it is not a default component of dust.

The only active GT creative tab is Items, whose native Basic Tape entry supplies
both the icon and the component item's creative stack. The other tabs and most
materials and components still require their real catalog dependencies. The
`kc263test:material_foundation` GameTest covers the distinct addon's material,
late registration rejection, post-event mutation, both codecs, dust tags and
creative rebuilds with both permission settings.

## N10b: first elemental catalog slice

The 26.3 `ElementMaterials` copies 56 of the 130 declarations from pinned
`origin/main` (`35b1af9b5`; `ElementMaterials.java` blob
`40a1f1e7ad0fe35e08f35c2f9dc72ef5ead91fa6`). This adds 55 materials beyond
N10a's Sodium. The 49 element-only declarations have no form properties on
main either; they are not substitutes for materials with missing dependencies.
The other seven are Barium, Boron, Caesium, Calcium, Iodine, Phosphorus and
Sodium. Each generates its normal, small and tiny dust through the native
material/prefix loop, with the original tag paths, icon sets and amounts of
one, one quarter and one ninth material unit, respectively. Generated item
definitions provide the two material tints, leaving shiny overlays untinted.

The 74 other elemental rows stay out whole: they require at least one fluid,
ore, hazard, or other unsupported declaration dependency. For example, Sulfur
keeps its ore requirements and `FLAMMABLE` flag on main rather than becoming a
partial dust row here; none of the 56 admitted rows declares flags. No row in
this slice has ingot, gem or `FORCE_GENERATE_BLOCK`, so no storage block is
admitted. Fluids, generated recipes and the Material Items tab are not in this
slice; that tab's native icon requires an Aluminium ingot.

| Live `gtceu` registry | 26.3 | Main baseline |
| --- | ---: | ---: |
| Blocks | 8 | 4,362 |
| Items | 29 (21 material forms) | 9,332 |
| Fluids | 0 | 776 |
| Materials | 56 | 657 |
| Data component types | 1 | 52 |
| Creative tabs | 1 | 8 |

`kc263test:material_catalog` checks the exact material and generated-item ID
sets, the canonical material and prefix on every dust stack, loaded common
tags, and positive and negative form eligibility. The artifact verifier checks
packaged translations, item definitions, textures and tags; the separate
client/server datagen gate checks that the generated resources reproduce.

## N10b: native Neon gas forms

The second tranche adds exactly one complete elemental declaration, Neon
(`.gas().color(0xFAB4B4).element(GTElements.Ne)`), from the same pinned main
blob. The previous 56 declarations are unchanged. The `fluid` material
property binds the primary `gtceu:gas` storage phase to the actual NeoForge
source. Registrate supplies `gtceu:neon`, `gtceu:flowing_neon`, their shared
`gtceu:neon` fluid type, and `gtceu:neon_bucket`. The native default gas
declaration has a bucket but no placeable fluid block. The bucket uses the
original gas sprite and material tint through the 26.3 fluid model API.
Both common fluid tags (`c:neon`, `c:gaseous`) get the source only, matching
the pinned main material tag hook.

| Live `gtceu` registry | First tranche | With Neon |
| --- | ---: | ---: |
| Blocks | 8 | 8 |
| Items | 29 | 30 |
| Fluids | 0 | 2 |
| NeoForge fluid types | 0 | 1 |
| Materials | 56 | 57 |
| Data component types | 1 | 1 |
| Creative tabs | 1 | 1 |

`kc263test:material_forms` verifies registry identity, source and flowing
states, gas properties, the linked bucket and its fluid capability, loaded
tags, and absence of a fluid block. The catalog test still gates the exact elemental and solid
item-form ID sets. K24 Fabric (`1fba01596`, fluid binding `ae4a1eacc`) is
corroboration for phase, bucket and tag behavior, not a parity target. Other
fluid phases and custom declarations, storage blocks, material recipes and
additional creative tabs remain out of scope.

## N10b: native simple GAS and LIQUID batch

The next tranche adds 131 complete declarations from pinned main `35b1af9b5`:
12 elemental declarations and 119 fluid-only non-elemental declarations.
Including Neon, 39 GAS and 93 LIQUID families each have a native source,
flowing fluid, shared NeoForge fluid type and bucket, without a placeable
fluid block. The `c:<material>` and `c:gaseous` or `c:liquid` tags contain
the sources, not flowing variants. Six of the new elemental liquids also
generate their original three dust sizes. No ingot or storage-block
declaration is added by this batch.

The [manifest](neoforge-26.3-fluid-batch.json) records all 380 fluid-bearing
declarations scanned, the 132 admitted chains with their pinned fingerprints,
and 248 excluded rows with reasons. Exclusions include incomplete solid
forms and component dependencies, fluid blocks and attributes, hazards,
vanilla aliases (Water, Lava and Milk), and multi-phase or plasma materials.
Bismuth and its storage block belong to the separate storage branch. Recipe
consumers and extra creative tabs remain outside this tranche.

| Live `gtceu` registry | With Neon | With fluid batch |
| --- | ---: | ---: |
| Blocks | 8 | 8 |
| Items | 30 | 179 |
| Fluids (source and flowing) | 2 | 264 |
| NeoForge fluid types | 1 | 132 |
| Fluid buckets | 1 | 132 |
| Materials | 57 | 188 |
| Data component types (on the N11 base) | 2 | 2 |
| Creative tabs | 1 | 1 |

`kc263test:material_forms` checks the live family, storage phase, type, bucket
capability and loaded tags of every admitted GT fluid. The manifest verifier
checks the pinned Java chains and texture bytes, packaged bucket models and
tags, and the native test's reported fluid IDs. The separate client/server
datagen gate checks byte-for-byte reproduction of generated JSON.

## N11: machine recipe codecs

`kc263test:recipe_codecs` verifies the first native GT machine recipe types,
their registered serializers and recipe payloads. See [the N11 codec notes](neoforge-26.3-recipe-codecs.md)
for the exact datapack rows, transport boundaries, and test scope.

## N13: first strict crafting slice

The native `gtceu:crafting_shaped_strict` serializer loads the original
`gtceu:shaped/warning_sign_bio_hazard` from the built-in datapack. The exact
pattern and `c:dyes/yellow`/`c:dyes/black` bindings come from
`MetaTileEntityLoader` at `35b1af9b5`. The two original block IDs and their
matching block items, `gtceu:solid_machine_casing` and
`gtceu:bio_hazard_sign_block`, come from that revision's `GTBlocks`. They retain
their iron-block properties, spawn restriction, textures, translations,
pickaxe-or-wrench tag and self-drop tables. The input casing's Steel-dependent
crafting recipe, the Decoration tab, tool/config behavior, connected textures and recycling metadata are not
part of this slice. The N10b registry counts above are that tranche's baseline;
N13 adds two block IDs and two block-item IDs, not material forms.

Strict matching permits translation, not mirroring. Empty outside borders trim
normally; inner spaces must stay empty and stray ingredients outside the bounds
prevent a match. Assembly, recipe-book placement/display and stack-sensitive
remainders use the native shaped crafting path. `kc263test:strict_crafting`
checks the live recipe registry, real crafting menu and recipe-book placement
and ghost request. `kc263test:strict_invalid_layout` checks reflected, obstructed
and malformed layouts. `kc263test:strict_components` uses a test-mod-only recipe
to check partial and exhaustive NeoForge component ingredients and output transport, and verifies
that taking the result returns a milk bucket's empty bucket to the original slot.
No client GUI capture is claimed.

The remaining strict catalog (including molds and fluid-cell component-clearing),
energy-transfer recipes, and fluid-container extraction recipes are not ported
here. The default-off main `brick_from_water` row remains off; a fluid tranche
must preserve its gate instead of treating that row as default content.

## N02: recipe loading

`kc263test:recipe_reload` exercises the pre-freeze recipe registry and the
published final `RecipeManager` snapshot at startup and across reloads.
The port generates the original `gtceu:shaped/rubber_sign_stick` recipe
from the registered items and the incoming `c:rods/wooden` item tag. The
in-memory `gtceu:dynamic_data` layer goes below the selected datapacks; an
exact `minecraft:tnt` recipe mask goes above them. Its corresponding
vanilla recipe-book advancement is masked too: 26.3's `recipe_unlocked`
criterion holds a recipe reference that must bind before the registry freezes.
The mask ports the
default-true option from 1.21.1, not its configuration toggle. These layers
only exist in the registry loader's resource view, not in `/datapack list`.

On a fresh disposable server, `-Dgtceu.recipeSnapshotDir=/absolute/path`
opts in to `recipes-1.jsonl`, `recipes-2.jsonl`, and so on. The dump uses the
1.21.1 determinism snapshot's sorted `origin`, `type`, `id`, `recipe` records
and its schema/count trailer. The recipe payload is the 26.3 codec output
and includes vanilla recipes, so the two full dumps are not interchangeable.
The in-memory index is replaced as a whole from the installed server manager,
not from discovered JSON files. No files are written by default.

This is one generated shaped recipe and one default GT removal. It does not
port GT machine serializers, addons, derived or proxy recipes, recipe viewer
sync, or caches for unported machine consumers.

## N03: LV electric furnace models

`gtceu:lv_electric_furnace` uses the `gtceu:machine` geometry loader and the
separate `gtceu:machine` blockstate codec. The geometry resolves GT casing and
front assets during each resource reload. The blockstate model picks a rotated
casing and a front part from the passed state and neighbor snapshot. It does
not read a live block entity on chunk workers or cache positional selections.
The block item uses the same geometry loader with an idle, north-facing preview.

`kc263test:machine_model` checks all four facings and all four recipe display
states. `working` and `waiting` show the active artwork; `idle` and `suspend`
show the idle artwork. In this slice, a powered lever directly behind the
furnace suppresses the active overlay without changing the furnace state.
The client rebuilds the affected section via the ordinary neighbor block
update, including across a section boundary. The lever is a presentation input,
not a port of machine redstone control. The furnace has no recipe processing,
machine block entity, cover, paint, or bloom here. The emissive artwork is
fullbright geometry, not a bloom pass or an in-world light source.
