# F14 packaged network fixture (Minecraft Fabric 1.21.1)

See [F14's network contract](../F14-NETWORK.md) for the production registration and the dedicated GameTests covering malformed DTO rejection. This standalone companion is not a release or server mod. It launches the **remapped production K&C and ModularUI JARs**, plus pinned Fabric API and Configuration, in a fresh private Xvfb client profile for each case. It drives ordinary vanilla single-player Quick Play; it does not route around the login state machine, publish to LAN, alter `online-mode`, or use a real launcher account, save or desktop session.

| Case | Client fixture change | Required outcome |
| --- | --- | --- |
| `HELLO` | None; observe only | Production sends configuration hello v1, production client echoes v1 and the challenge, both sides reach play JOIN on their main threads, and the production client reports the identical world ID sent by the server. |
| `MISSING` | Unregister only the per-connection client `gtceu:hello` receiver before Fabric advertises its capability | Server observes no hello capability; no hello, reply, play JOIN, or world ID; client receives the exact requires-K&C disconnect and shows the disconnect screen. |
| `MISMATCH` | Replace only the per-connection hello receiver; reply v2 with the same challenge, using the production codec | Server receives a normal versioned reply, not malformed data; exact v1/v2 mismatch disconnect, with no play JOIN or world ID. |

All three use vanilla/Fabric configuration handlers with the real server code. The integrated server uses Netty's local object transport. The companion also encodes and decodes observed payloads using the actual native packet codecs and checks the corresponding Fabric payload registries. Those byte round trips complement the local transport; they are **not** observations of TCP framing, compression, encryption, or independent Loader processes. `MISSING` tests the no-capability branch, not a separately installed unmodded client. No sanctioned dedicated identity means no authenticated remote interoperability claim.

## Run

Requires Linux x86-64, Java 21, Gradle 8.12.1, `xvfb-run`, `xauth`, Mesa llvmpipe, and Python with `nbtlib`. Supply an approved Minecraft 1.21.1 launcher **artifact cache** (`versions/1.21.1/`, `libraries/`, `assets/`), a disposable flat-world 1.21.1 `level.dat` template, and a fresh evidence directory. Only the version metadata, libraries, vanilla JAR and assets are read from the cache. No launcher profile configuration or state is copied. Build the K&C and ModularUI JARs in the target `fabric/` project before running the fixture.

```sh
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64
export PATH="$JAVA_HOME/bin:$PATH"
flock /tmp/kc-jvm.lock ./fabric/gradlew -p fabric --offline --no-daemon remapJar :modularui:remapJar
flock /tmp/kc-jvm.lock ./fabric/gradlew -p fabric/tools/k16-f14-peer --offline --no-daemon remapJar

python3 fabric/tools/k16-f14-peer/run.py \
  --profile "$ARTIFACT_CACHE" --flat-level-dat "$FLAT_LEVEL_DAT" \
  --output "$NEW_EVIDENCE_DIR" --kc "$REMAPPED_KC" --modularui "$REMAPPED_MODULARUI" \
  --configuration "$PINNED_CONFIGURATION" --fabric-api "$PINNED_FABRIC_API" \
  --peer fabric/tools/k16-f14-peer/build/libs/kc-k16-f14-peer.jar
```

Add one or more case names to run a subset. `--expected-version` defaults to `1`; the mismatch case replies with that version plus one. This permits retesting a protocol version bump that preserves the F14 wire shape and disconnect format. `run.py` acquires `/tmp/kc-jvm.lock` itself, so do not wrap it in another `flock`. It uses Gradle's artifact cache for Fabric Loader 0.16.14 and its libraries (override with `--gradle-cache`), verifies the Fabric API and Configuration JAR pins, and writes `inputs.json` (paths and SHA-256), one complete console log per case, and `verdict.json`. Each case is bounded. Worlds and launch profiles are deleted on exit. The logs record integrated join/thread observations, exact rejections, and native payload-body encoding evidence.

The fixture reports its protocol verdict before requesting vanilla client shutdown. The runner records protocol assertions and process exit separately: `0` means all protocol cases passed and all JVMs shut down cleanly; `1` means protocol failure or a runner error; `2` means all protocol cases passed but at least one JVM had a nonzero exit. On the tested Xvfb host, vanilla graphical shutdown aborted inside LWJGL after the protocol results, so the network coverage is valid but the full run is not clean. A timeout never counts as a passing run.
