# Registrate for Keel & Crucible, NeoForge 26.3

This is a Keel & Crucible port of [tterrag1098/Registrate](https://github.com/tterrag1098/Registrate), not an upstream release. Registrate source (including K&C modifications) is available under the Mozilla Public License 2.0; see `LICENSE`. The corresponding source is the `registrate-26.3/` directory of the K&C checkout from which this library was built. `:registrate-26.3:sourcesJar` also archives that Java source and its license.

## Verified baseline

- Source: [upstream commit `254c351564e8a6b46b22152f7217477881a81585`](https://github.com/tterrag1098/Registrate/tree/254c351564e8a6b46b22152f7217477881a81585), its 26.2 NeoForge line. Upstream's `gradle.properties` pins NeoForge `26.2.0.6-beta` for this commit.
- Archive: [`codeload.github.com` tarball at that commit](https://codeload.github.com/tterrag1098/Registrate/tar.gz/254c351564e8a6b46b22152f7217477881a81585), SHA-256 `3d27d9a516f118e3122681e78b95b3bfff546d742f222d63c0938c48c271d2ba`. The upstream `LICENSE` is unchanged, SHA-256 `1f256ecad192880510e84ad60474eab7589218784b9a50bc7ceee34c2b91f1d5`.
- Imported baseline: `src/main/java` (64 Java files, 7,368 lines) and `lombok.config`. Upstream demos/tests, generated testmod resources, build tooling, publication and CI configuration are not shipped. The historical `MC26.2-1.6.8` binary is neither used nor asserted to derive from this commit; no upstream binary is repackaged.

## Build contract

- Java 25, Minecraft 26.3, NeoForge `26.3.0.119`; the parent build supplies ModDevGradle `2.0.149` and the Gradle `9.9.1` wrapper.
- Gradle project `:registrate-26.3`, fork coordinate `com.keel.crucible:registrate-26.3:26.3.0-kc-n09.1`. The binary is `registrate-26.3-26.3.0-kc-n09.1.jar`, manifest `FMLModType: GAMELIBRARY`, no standalone mod descriptor. Install exactly one copy through the parent mod's `jarJar` dependency. This is not a Maven publication.
- The original `com.tterrag.registrate` Java packages and module name are intentionally preserved. The supported launch profile is one Registrate provider, this JAR. Another installed mod bundling Registrate (such as Create) is not supported by this proof; a distinct fork coordinate cannot make duplicate classes safe.

## Port scope and API changes

- Block, item, and block-entity builders still use NeoForge's actual `RegisterEvent` and upstream `DeferredHolder`-backed entries; registry IDs, `Properties.setId`, registration callbacks, and the fluent builder surface are retained. `Registrate.create(modId)` installs the listeners on that mod's event bus. Do not attach the same instance again.
- Client datagen uses the real `ModelProvider` collectors, builds block models before item definitions, and emits language resources. Server datagen attaches tags (block before item), data maps, and generic server providers. Run client and server data generation to separate output directories: NeoForge gathers registry-backed JSON in both, but ordinary providers are side-specific.
- Loot, recipes, advancements, and custom datapack entries use `GatherDataRegistryEntriesEvent`, which routes real bootstraps into the correct registry layer. `ProviderType.LOOT` and `ADVANCEMENT` are callback `GeneratorType`s now, like `RECIPE`; there is no separate `RECIPE_RUNNER` or `DYNAMIC` file provider. Use `getDataGenInitializer().add(...)` to contribute vanilla single- or multi-registry bootstraps. Registry generation can invoke callbacks in both global and mod-local lookups; callbacks must not depend on being called just once, nor retain a bootstrap's provider to write to later.
- The legacy furnace fuel data map was replaced by the vanilla cooking fuel component. The removed `compostable(float)` API is not emulated; use `compostable(ResourceKey<ContextIntProvider>)` with a vanilla or datapack layer provider. Recipes now use registry keys and loot number helpers use the 26.3 typed context number model; old file-runner/number-provider signatures are not binary compatible.
- The other retained upstream builders and helpers are not a blanket compatibility claim. Entity, fluid, menu, custom model helpers, creative-tab extensions, other third-party Registrate callers, and interoperability with another Registrate copy are outside the K14 proof. No upstream demo or generated testmod assets are in the library.
