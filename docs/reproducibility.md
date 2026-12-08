# Release JAR reproducibility (Forge 1.20.1 line)

On this line ModDevGradle (legacy Forge, 2.0.86 as upstream's 1.20.1 branch uses) decompiles and recompiles Minecraft
before it compiles the mod. That can't be switched off here, unlike on the NeoForge 1.21.1 line: the binary-patched
Forge JAR lacks the injected interfaces GregTech compiles against (`gtceu$setRenderType` on `QuadLighter`), and three
anonymous subclasses then fail with `variable o is already defined` (tried with ModDevGradle 2.0.149's
`disableRecompilation`, 2026-12-07). Builds are compared with recompilation on.

The distributable JAR on this line is the **reobfuscated** one, `reobfJar`'s output
(`keel-and-crucible-forge-1.20.1-<version>.jar`); `stageReleaseJar` copies it to `build/release/`. The plain
`jar` task makes the `-dev` JAR with development names, which players can't run. Compare the whole distributable
JAR, not the `-dev`, `slim` or sources JAR. Use the same checkout, wrapper distribution, dependency artifacts, and
exact Java vendor and patch level as the release workflow. Leave `SNAPSHOT` and `VERSION_SUFFIX` unset for a
release. Use `umask 0022` for the first checkout and build, and `umask 0002` for the second. Build in two clean
trees with separate Gradle invocations (`--no-daemon --no-build-cache`), then compare the staged artifacts with
`cmp` and `sha256sum`. Equal entry contents are not enough: ZIP timestamps, entry order, and Unix modes also affect
the hash. Archive tasks store directories as `0755` and files as `0644` regardless of their permissions on disk.

From each checkout, with Temurin `17.0.21+9` on `PATH` and in `JAVA_HOME`:

```sh
./gradlew --no-daemon --no-build-cache clean build spotlessCheck stageReleaseJar
python3 tools/check-release.py build/release/*.jar
sha256sum build/release/*.jar
```

`tools/check-reobf.py build/release/*.jar build/libs/*-dev.jar` then checks that every override in development
names is still an override in the release jar's production names. AutoRenamingTool, which does the renaming, runs
on every processor and once renamed half of a method family on a loaded CI runner; CI runs the check after both
release builds. It also checks interface methods that a class implements with a method it inherits, such as a
block entity's `getBlockPos()`, which the renamer renames only in the superclass; a default method that forwards to
the inherited method passes, read from its bytecode: it must call the inherited method's production name with
`invokevirtual`, its cast and the call's class must each be the implementing class or one of its superclasses, and the
method must resolve from the call's class upward in production names, as the JVM resolves it.
`tools/test-check-reobf.py` pins that rule on fixtures compiled by `javac`.

The Gradle wrapper verifies the distribution ZIP. ModularUI is resolved from its timestamped Maven coordinate
(build 25 of `modularui-mc1.20.1`), not whichever binary `3.3.1-SNAPSHOT` currently names, and MixinExtras is
pinned to 0.5.5 rather than the newest build in its range. Forge embeds the original dependency jars unchanged;
repacking them would break the checksums recorded in `NOTICE`.

The sections below record the NeoForge 1.21.1 line's kc.1 investigation, which found why the compile classpath
matters.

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
