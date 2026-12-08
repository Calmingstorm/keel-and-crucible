# F07 packaged Fabric 1.21.1 client integration

Local/disposable only. The `gtceu` production JAR supplies the loader, render snapshots and tints. A separate client-only companion `kc_f07_test` supplies fixture registry IDs and server-side commands inside an isolated integrated world. No fixture IDs or assets are shipped by the F05 Gradle project. The launcher never connects to a multiplayer server.

## Run

Requires the F03 test files on this host, Java 21, cached Loom 1.10.5/Fabric API 0.116.19+1.21.1, Python 3 with Pillow, Xvfb, and at least 8 GiB available RAM. Follow the campaign's `/tmp/kc-jvm.lock` rules; the parent hands off the JVM lane before any Gradle build or client launch. The initial production `remapJar` runs separately under the same lock. Run from `fabric/tools`:

```sh
scratch=/home/odin/projects/kc-f07-client
./f07_client_prep.py provision # first run only; use verify-prepared for an existing scratch client
bash ./f07_client_build.sh /absolute/path/to/remapped-f07.jar build-run1
w="$scratch/build-run1"
./f07_client_prep.py stage "$w/f07-production.jar" "$w/companion/build/libs/kc-f07-client-companion-0.1.0.jar" \
    /absolute/path/to/official-modrinth-configuration-3.1.1.jar \
    ../modularui/build/libs/modularui-fabric-1.21.1-3.3.1-kc.1.jar \
    /absolute/path/to/energy-4.1.0.jar
./f07_client_launch.sh --check
./f07_client_launch.sh
```

In a second shell, after the client log reports local world/player join and both fixture probes pass:

```sh
out=/home/odin/projects/kc-f07-client/captures-run1
python3 -u ./f07_client_capture.py --suite full --out "$out"
python3 ./f07_client_check.py --suite full --captures "$out"
```

Stop the private launcher with `kill -TERM "$(cat /home/odin/projects/kc-f07-client/game/tmp/f07-x11.*/launcher.pid)"` (verify one exact match first). The wrapper waits for its specific Java and Xvfb children to exit, then releases both locks. Confirm `127.0.0.1:25707` and the private display are gone. Do not copy game config, private bearer files, or the scratch client wholesale into published evidence.

YAMC is pinned to the newest checked GitHub release `0.10.1`, verified Fabric `+1.21.1` SHA-256 `fd31f2ea956ce11c3a44b6bda4c13001799ab1f4b6d83cb33d63ac42c3011cdd`. The Odin MCP management endpoint gave HTTP 401 without an admin bearer; use the authenticated YAMC MCP loopback directly, as in F03. If the operator provisions a native entry, enable only the per-run entry and verify disable/remove after. No entry is created by this harness.

## What the tests actually exercise

- F03's SHA-256 pinned unmodified NeoForge K&C `8.0.0-kc.4` JAR supplies the byte-for-byte GT `gtceu:machine`, `gtceu:pipe` and `gtceu:facade` JSON, transitive templates, textures, `.mcmeta` and licenses. An emitted manifest hashes the files. Only blockstate mappings are selected for the companion's namespace; item aliases copy stock JSON. There is no handwritten replacement of the production loader or its assets.
- The EBF, casing/coil, hatches, and IV Quantum Tank shell use real assets and placements from F03. Matched pairs verify the same F03 teleport pose and rounded player observation, FOV, HUD, framebuffer dimensions, and time/platform setup. The NeoForge EBF is native, formed and recipe driven. The Fabric fixture changes only `recipe_logic_status` on the same placed block using an integrated-server block-entity packet and the production snapshot invalidation entry point. No recipe, structure validation, energy or actual F08 gameplay is claimed. Coils stay idle to isolate machine appearance. Tank is an empty-shell comparison only; the native tank fluid/readout is not ported by this harness.
- The CTM check adds/removes the same diagonal as F03 and samples a previously existing neighbor, not merely the newly filled space. The reload matrix witnesses real resource reload, then separately replaces a stock emissive sprite and an inline idle model in a scratch resource pack. Screenshots must show the replacements and removal must restore the baseline.
- The normal duct pipe uses stock directional parts and restrictors, production snapshot paint, the stock shutter sprite, and red wool as the facade target. These are real visual states driven by fixture commands, not proof of network creation, wrench/crowbar interaction, cover or facade registry/gameplay, or cable parity. No NeoForge photograph is called matched unless a real native control exists at that camera.
- The tint companions register isolated materials, wires and two fluids, query actual Fabric provider registrations, baked item tint indices and atlas sprites, and optionally capture their on-screen appearances. Tank fluid dynamics, bloom compositing and optional renderer parity belong to later integration; standalone FRAPI emissive lighting is not bloom.
