# Keel & Crucible: Fabric 1.21.1

This is an integration build, not a playable port or a publishable release. The root project remains the independent NeoForge build and canonical gameplay source. Build Fabric from a Git checkout with the reviewed native commit available (not from a source ZIP). JDK 21, Python 3.10+ and Git are required. The wrapper pins Gradle 8.14; Loom 1.10.5 uses official Mojang mappings, Loader 0.16.14 and Fabric API 0.116.19+1.21.1.

```sh
cd fabric
./gradlew --no-daemon --max-workers=4 --no-build-cache clean build verifyGameTests
```

On the campaign host, check for at least 8 GiB available and run the command under the lane's JVM lock. The remapped artifact is `build/libs/keel-and-crucible-fabric-1.21.1-8.0.0-kc.4.jar` (`gtceu`). `build/devlibs/` is named development output, not for installation. `verifyGameTests` runs the dedicated test server and validates both its discovery manifest and `build/gametest.xml`; a zero exit with a missing or incomplete report is not a pass. The Fabric PR job runs this command on in-repo PRs to `fabric/1.21.1`. See [GameTest parity](gametest/README.md) for the distinction between the default harness pilot and the canonical gate.

## Projection and loader boundaries

- `profiles/baseline.json` pins the canonical inputs. `tools/project.py` compares selected HEAD, index and worktree bytes with the reviewed Git snapshot on each build, while allowing unrelated Fabric edits. `build/projection/ledger.json` records all reviewed paths, rule IDs and input/output digests. Extend the scope through reviewed profile entries; do not add the root Java/resources wholesale. `tools/check_projection.py` exercises the transform and its rejection cases. The other profiles preserve the F04 replay (see `profiles/README.md`).
- `build/projection/java` and `resources` supply the projected block-state properties and locale in the runtime build. `fixtureJava` is for the preserved F04 replay only; fake collaborators and gameplay slices are not production sources. Native adapters live in `src/main` (both environments) or `src/client` (client only). The separate `src/gametest` mod is not packaged.
- Put shared initialization in `GTFabric`. Do not reference client symbols there, even behind an environment check. Use the `client` entrypoint and client-only mixin configuration for Minecraft models, rendering and screens. `verifyFabricJar` checks common class references in both named and intermediary bytecode, including client ownership and the split intermediary Minecraft client classes; the dedicated run verifies the runtime boundary.
- The single access widener translates the `CraftingInput(int, int, List)` constructor rule from the native AT. `validateAccessWidener` validates the named rule, the remapped artifact verifier checks its intermediary form, and a GameTest invokes the widened constructor. Do not copy the whole NeoForge AT or widen client access from common code without an actual use.
- Required Mixin injections at `ReloadableServerResources.loadResources` and client-only `ModelManager.reload` demonstrate source isolation, target remapping and strict match counts (`require`, `expect`, `allow` all 1). The common injection must execute on the dedicated server; the client injection is inspected in the remapped JAR. They currently record bootstrap markers, not GT recipe/loot reload or dynamic model behavior. Add new injections with an explicit side and an exercised or inspected target rather than copying the native mixin list.
- `verifyFabricJar` checks the packaged metadata, notices/licenses, expected asset bytes, and rejects retired art anywhere in packaged assets. F05 includes the audited Monocraft sheets, their definitions and license, but no machine art or sounds. The bootstrap profile is not the full release art/subtitle gate. No dependency JAR is nested in F05; Fabric API is external.

## Next packets

- **F06:** Add the chosen registry/config/UI dependencies here, not to the root build. Verify any Loader floor change (F01 used 0.20.1) against Minecraft 1.21.1, and update both Gradle pins and metadata. If nesting becomes necessary, replace the no-nesting check with an explicit mod-ID/artifact/hash inventory and update the notices before distribution.
- **F07:** Start model loading, tint and render-data work in `src/client`. The client reload target is already wired. Exercise the actual reload and rendering in an isolated client; a remapped selector inspection is not a render test.
- **F08:** `FabricRegistryBootstrap` registers the actual element and material-icon registries and a subset of vanilla-registry entries. It leaves unported registries absent. See [the reload and parity checks](tools/registry-snapshot-evidence.md) and [the admitted and deferred tags](tools/TAG-PROJECTION.md). Full parity is not met. Remaining content must supply real entries and preserve their order and holders before admitting its dependent tags; the F05 resource marker is not a recipe loader.
- **F12:** [Gameplay hook scope and test coverage](tools/gameplay-hooks.md). Use ordinary block interaction for machine and menu bindings; the laser-pipe compatibility hooks do not take over general use or break dispatch.

## Production dispatch check

From `fabric/`, run `./gradlew verifyProductionRemap verifyRemapFixtures` with a full Java 21 JDK.
The first task compares the named input and intermediary output of `remapJar` against Loom's
classpath, checking declared overrides and interface methods implemented through a superclass.
An inherited implementation with a different runtime name is accepted only when a default's
bytecode demonstrably forwards to it. The checker reads classfiles, not arbitrary runtime Mixin
effects: declare interfaces explicitly if the implementation otherwise depends on Loom's
development-only interface injection. The second task runs isolated, test-only fixtures against
named and intermediary Minecraft. None of the fixture classes are shipped.
