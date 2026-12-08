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

The helper acquires `/tmp/kc-jvm.lock2` and checks available memory during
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
bash tools/smoke-263-packaged.sh /path/to/server-template build/libs/*-port.jar /path/to/new-evidence-directory
```

The harness runs only the packaged mod, not the dev classpath or test mod.
It creates a fresh world in a loopback-only network namespace, records the
listener and bootstrap marker, shuts the server down, and removes its world.

## N10a: registry foundation slice

The material registry closes to new entries, verifies the live declarations,
posts `PostMaterialEvent`, and verifies again before native registry freeze.
The active material is the original Sodium declaration; its dust is generated
from the real `dust` prefix. `item_material` stores a namespaced registry key
on disk and a synchronized registry ID on the wire. The test deliberately adds
it to a stick to exercise transport; it is not a default component of dust.

The only active GT creative tab is Items, whose native Basic Tape entry supplies
both the icon and the component item's creative stack. The other tabs and most
materials and components still require their real catalog dependencies. The
`kc263test:material_foundation` GameTest covers the distinct addon's material,
late registration rejection, post-event mutation, both codecs, dust tags and
creative rebuilds with both permission settings.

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
