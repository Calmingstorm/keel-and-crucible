# N09: NeoForge 26.3 Registrate and rubber wood slice

This is not a general K&C release. The root project compiles only the explicit
26.3 allowlist. The old 1.21.1 GT builders, machines, pipes, materials,
recipes, other wood content, and client integrations remain inactive.

| Registry | Active IDs |
| --- | --- |
| Block | `gtceu:rubber_planks`, `gtceu:rubber_sign`, `gtceu:rubber_wall_sign` |
| Item | `gtceu:rubber_planks`, `gtceu:rubber_sign` (places both signs) |
| Block entity | Existing `minecraft:sign`, valid for both sign blocks |

The real registrations are an extraction of `GTBlocks` and
`CommonProxy.addValidBlocksToBETypes`, migrated onto the real Registrate
builders. Registering a new GT sign entity type would break its existing
save key. `kc263test:registrate` places both real signs, checks their
type and sign text save/load, and exercises a new Registrate-owned block,
item and BE separately with a private `kc263test:registrate_fixture`.
The fixture is never packaged in K&C. This does not qualify opening an
existing world with the partial mod.

Upstream provenance, source availability and port details are in
[`registrate-26.3/SOURCE-NOTICE.md`](../registrate-26.3/SOURCE-NOTICE.md).
The nested library retains the upstream package and module name. Install
only the packaged K&C JAR, with no second Registrate copy. Create and other
mods bundling Registrate are outside the supported profile. A new Maven
coordinate is not a fix for Java class collisions.

## Reproducing the gates

Use Java 25. On the campaign host invoke Gradle through
`bash tools/locked-gradle-263.sh`; on CI use `./gradlew`.

```sh
bash tools/locked-gradle-263.sh --offline --no-build-cache clean build verifyRegistrateArtifact verifyRegistrateDatagen
bash tools/locked-gradle-263.sh --offline verifyGameTests -PgameTestId=kc263test:registrate
bash tools/locked-gradle-263.sh --offline verifyGameTests -PgameTestId=kc263test:bootstrap
```

Client and server data generators run headlessly and separately into clean
`build/n09-datagen/client` and `build/n09-datagen/server` directories. The
verifier compares paths and SHA-256 to `src/26.3/generated`, the copy the
packaged build uses. NeoForge 26.3 runs reloadable registry bootstrap in
both modes; overlapping files (here, loot) must be byte-identical. Do not
point datagen directly at runtime source. For intentional updates, inspect
the new output and replace only the matching assets and data, then verify.

26.3 renders sign geometry from baked block models. The 32×32 block sprite
repacks the pixels from K&C's former 64×32 rubber sign entity texture. The
UV layout was checked by reproducing the corresponding vanilla spruce
sprite from the old vanilla texture (every nontransparent pixel matched).
The original plank and sign inventory textures are reused as-is. This is
a model/texture graph check, not a client visual or GUI validation.

`verifyRegistrateArtifact` checks the packaged `gtceu` ID, generated assets,
item definitions, tags and loot, exactly one MDG Jar-in-Jar record with the
expected identity and MPL license, Java 25 classes, and that neither test
classes nor another Registrate copy are in the product. The standalone
`tools/verify-263-registrate.py <artifact> --peer <other.jar>` additionally
rejects a competing Registrate provider in each supplied peer and its
nested JARs. Only a cold installed NeoForge server proves loader discovery.
Its `K14_N09_READY` marker follows runtime ID and valid-block checks for
the packaged planks, signs and vanilla BE.
