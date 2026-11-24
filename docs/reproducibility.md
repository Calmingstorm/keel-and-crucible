# Release JAR reproducibility

The release and CI builds compile against the same named, binary-patched Minecraft
JAR from NeoForge. `gradle/scripts/moddevgradle.gradle` sets
`ModdingVersionSettings.disableRecompilation` explicitly, independently of `CI`.
Use `-PrecompileMinecraft` to get recompiled Minecraft and attached sources for
IDE development. Do not use this flag (including via `gradle.properties`) to
produce or compare release artifacts.

Compare the whole distributable JAR, not the `slim` or sources JAR. Use the same
checkout, wrapper distribution, dependency artifacts, and exact Java vendor and
patch level as the release workflow. Leave `SNAPSHOT` and `VERSION_SUFFIX` unset
for a release. Use `umask 0022` for the first checkout and build, and `umask 0002`
for the second. Build in two clean trees with separate Gradle invocations
(`--no-daemon --no-build-cache`), then compare the staged artifacts with `cmp`
and `sha256sum`. Equal entry contents are not enough: ZIP timestamps, entry order,
and Unix modes also affect the hash. Archive tasks store directories as `0755`
and files as `0644` regardless of their permissions on disk.

From each checkout, with Temurin `21.0.13+9` on `PATH` and in `JAVA_HOME`:

```sh
./gradlew --no-daemon --no-build-cache clean build spotlessCheck stageReleaseJar
python3 tools/check-release.py build/release/*.jar
sha256sum build/release/*.jar
```

The Gradle wrapper verifies the distribution ZIP. ModularUI is resolved from
its timestamped Maven coordinate, not whichever binary `3.3.1-SNAPSHOT`
currently names. NeoForge embeds the original dependency jars unchanged;
repacking them would break the checksums recorded in `NOTICE`.

## Why five kc.1 class files differed

For commit `5c8293fc3414acc4401e6140df97c38dd625cde6`, CI and a default local
build did not give `javac` the same Minecraft classes. ModDevGradle 2.0.141
defaults to skipping recompilation when the environment variable `CI` is
exactly `true`. NeoForm Runtime produces `binaryWithNeoForge` on that path;
locally it ran `decompile`, `transformSources`, and `recompile` to produce
`compiledWithNeoForge`. Both compile classpaths reported NeoForge `21.1.248`.

| Class under `com.gregtechceu.gtceu` | Difference in the kc.1 CI artifact |
| --- | --- |
| `common.data.GTBlocks$1` | Anonymous constructor debug names from `BlockItem`: `p_40565_`, `p_40566_` vs `block`, `properties`. |
| `common.data.GTParticleTypes$1` | Anonymous constructor debug name from `ParticleType`: `p_123740_` vs `overrideLimitter`. |
| `common.machine.electric.FisherMachine$1` | Anonymous constructor debug names from `FishingHook`: `p_150138_`, `p_150139_` vs `entityType`, `level` (also in the local variable type table). |
| `common.entity.GTExplosiveEntity` | Added synthetic bridge `getOwner(): Entity`, forwarding to `PrimedTnt.getOwner(): LivingEntity` for the `TraceableEntity` interface. |
| `common.loot.function.SetEUChargeFunction` | Added synthetic bridge `apply(Object,Object): Object`, casting the arguments and forwarding to `LootItemConditionalFunction.apply(ItemStack,LootContext): ItemStack` for the erased `BiFunction` interface. |

The first three differences are debug metadata. For the last two, `javap -v -p`
shows that both superclass methods with the bridge descriptor are present on
both inputs. The binary-patched classpath marks them `ACC_PUBLIC, ACC_SYNTHETIC`
(`0x1001`); the recompiled classpath also marks them `ACC_BRIDGE` (`0x1041`).
Against the binary classpath, `javac` emits the extra bridges in the GT subclasses.
No GT Java source or classfile post-processing change is needed.

### Controlled comparison

With Gradle 8.14, Temurin `21.0.13+9`, the same cached dependencies and
NeoForm Runtime inputs, and only the archive timestamp/order settings applied
through a temporary init script, two clean kc.1 source trees built with
`CI=true`, `--offline`, `--no-daemon`, and `--no-build-cache`. The JARs were
byte-identical (`cmp`):

```text
a34a8356c666a7a5a2595c10981ef7c6128a8e97c8a9a3256275ee6fe461f945
```

All 15,060 uncompressed entry payloads, including the nested JAR bytes, matched
the saved kc.1 CI artifact from run `45293824479`. The complete historical CI
archive still differed in ZIP metadata and entry order. With only the explicit
ModDevGradle setting overlaid on the kc.1 source, a third clean tree with `CI`
unset and no opt-in produced the same hash. With `CI=true` and
`-PrecompileMinecraft` on another clean tree, the hash switched to
`5cced5a9280390194996638b38dbb2ac53b6c764922c326dafaf20d89d3bd7b0` and the
five class entries differed again from CI. This also matched the prior
normalized Ubuntu OpenJDK recompiled build byte for byte.

These are kc.1 diagnostic hashes, not kc.2 release hashes. The experiment proves
repeatability in independent Gradle processes with the same resolved inputs,
not independent dependency provenance or equivalence across arbitrary JDKs.
