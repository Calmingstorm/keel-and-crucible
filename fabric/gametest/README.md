# Fabric 1.21.1 GameTest parity

The default `verifyGameTests` runs the Fabric-specific cases and two generated **harness pilots**. The pilots exercise the actual 1.21.1 registration API, native-style IDs, both required flags, batch setup, the canonical small NBT structures and both furnace data fixtures. They are not substitutes for any canonical case. Every default build also checks canonical registration metadata against the native baseline and scans both production JARs (including any embedded JARs) for test assets, metadata and class paths.

**What runs at F17:** no canonical gameplay test bodies are enabled in the default Fabric runtime yet (0 of 193). The generator checks all 193 cases and 15 batch hooks against the native reference. The two generated pilots exercise the canonical fixture bytes, not canonical test bodies; the other cases in the run are Fabric port tests.

**What waits for content:** the 191 required and two optional canonical bodies remain pending on Fabric. The inventory in `neoforge-1.21.1.tsv` preserves every ID and required flag. Machine, pipe, cover, recipe and material cases need their real production content and state; capability tests still need the corresponding test helper bindings to item/fluid transfer and energy, and the four required AE2 PatternBuffer cases need AE2 integration. The native exporter needs the live recipe state, not test stand-ins.

`./gradlew --no-daemon --max-workers=4 verifyGameTests -PcanonicalGameTests=true` generates and compiles the canonical suite against Fabric production. This mode is strict, with no fallback to pilots, and still stops at compilation at F17. Full canonical runtime parity is a release gate, not the scoped F17 harness gate. Do not add NeoForge to the Fabric classpath or register substitutes that turn unavailable cases into passes.

## Native reference

`neoforge-1.21.1.tsv` is from a fresh NeoForge 21.1.248 GameTest run at `d57b438ce119d802f69c3af4895a7d3d0fb80885`, with 193 discovered cases, 191 required and two optional. Every required test passed; `test_fluid_detector_cover` passed, and `wireless_transmitter_cover_test` was the only optional failure. The two natively gated stress methods retain their canonical default behavior; passing them does not imply the disabled workload ran.

To regenerate the reference after updating the canonical tree, use a disposable clean native worktree at the new pin. Copy `../tools/native/F17NativeCapture.java` into `src/test/java/com/gregtechceu/gtceu/gametest/` there. With Java 21 and the campaign JVM lock, run the root `./gradlew --no-daemon --max-workers=4 --no-build-cache runGameTestServer -PrecipeSnapshotRunDir=/absolute/new/run`. Compare `f17-discovered.tsv` and `f17-native.xml` from that run to the previous capture. Check the native results and review the manifest delta before updating the reference. The TSV columns are ID, required, structure ID, batch, timeout ticks, setup ticks, rotation, manual-only, attempts, required successes and sky access.

The generator calls the canonical methods directly via vanilla `@GameTestGenerator` and delegates to the canonical batch hooks. It keeps unprefixed snake-case logical IDs and explicit `gtceu:` fixture IDs, rather than accepting Fabric's default `class.method` names for the canonical suite. Vanilla/Fabric-specific cases keep those default names. Only the dev GameTest mod receives the generated Java and unmodified canonical resource tree. `verifyGameTests` compares both metadata and outcomes from the real Fabric server, including the optional failure allowlist. When production recipes are ready, also pass `-PrecipeSnapshotFile=/absolute/file.jsonl` in canonical mode to capture them before batch hooks run.
## Live Fabric recipe evidence

The normal Fabric suite can export its live, currently ported recipe slice without enabling the unsupported canonical test inventory. With Java 21 and at least 8 GiB available, run from the checkout root:

```sh
flock -w 14400 /tmp/kc-jvm.lock python3 -u fabric/tools/recipe_snapshots.py run \
  /absolute/new/evidence --reference /absolute/native/recipes.jsonl
```

Each boot gets a fresh game directory, and the exporter runs after resources load but before GameTest batches. It uses the schema from `tools/recipe-determinism.py`. A matching ID/type is reported separately from an exact payload match. The comparator only reports absent native recipe families; it does not treat them as a pass for parity. Compare full feature coverage separately from the two-boot byte-equality gate.
