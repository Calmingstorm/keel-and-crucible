# K13 headless runtime (private, local only)

Run from `spikes/modularui-26.3`. These scripts do not alter the Gradle project, an existing Minecraft profile, the active desktop, or Odin's shared/native MCP configuration. They do not publish anything. Do not commit staging directories, release jars, logs, tokens or screenshots into the repository.

## Prepare after coordinating the JVM slot

Each phase takes `/tmp/kc-jvm.lock2` and needs at least 8 GiB available. Do not wrap the commands in a second flock on the same file. Use Java 25 as in the K2 proof (NeoForge 26.3.0.119, MDG 2.0.149, Gradle 9.9.1). For the client you'll need `Xvfb`, `xauth`, `xdpyinfo`, OpenSSL, `ss`, and Mesa's `lvp_icd.json`.

```bash
bash locked-gradle.sh jar probeJar createClientLaunchScript
bash tools/prepare-server.sh --coordinated /tmp/kc13-neoforge-stage
```

The second command runs the official NeoForge installer and verifies the pinned SHA-256, installed launcher args, and installed library manifest. Pass a third argument to use a local copy of that exact installer. The stage contains no world or test config and can be reused across boots. Delete it when finished.

## Run

Choose a fresh evidence directory in an existing private parent. This example accepts the Minecraft EULA for this disposable boot and leaves the server in **online mode**. It does not attempt a login.

```bash
UI=build/libs/kc-k13-modularui-3.3.1-kc-n01.1.jar
PROBE=build/libs/kc13-probe-3.3.1-kc-n01.1.jar
bash tools/runtime.sh --coordinated dedicated /tmp/kc13-dedicated --accept-eula /tmp/kc13-neoforge-stage "$UI" "$PROBE"
```

For a **single-player integrated** test, with multiplayer disabled and no account, run:

```bash
bash tools/runtime.sh --coordinated integrated /tmp/kc13-integrated
```

For a **paired** client and dedicated server test, the explicit K&C disposable loopback exception in `K6-task-fabric-1.21.1-f06.md` lines 16–20 applies; pass the narrow opt-in. A fresh server and client run sequentially to readiness under the same lock and then stay alive together for the test. The server listens only on 127.0.0.1. It runs flat, peaceful and creative. Only the test name `KC13Devon` is preauthorized at gamemaster level; there are no account credentials. The client confirms the bind before launching quick-play, and the logs must show both the target and `KC13Devon` joining before automating it.

```bash
bash tools/runtime.sh --coordinated paired /tmp/kc13-paired --accept-eula /tmp/kc13-neoforge-stage "$UI" "$PROBE" --allow-disposable-offline
```

Foreground is recommended; if running detached, use a supervisor log and keep the PID. Use a second terminal for YAMC. `KC13_GUI_SCALE=2|3|4` (default 2), `KC13_DISPLAY=193`, `KC13_SERVER_PORT=25654`, and `KC13_YAMC_PORT=25655` are optional overrides. The client uses a cookie-authenticated 1920×1080 Xvfb, no X TCP listener, FML splash disabled, and Task 87's Vulkan llvmpipe/software/audio settings. The supervisor requires a Vulkan llvmpipe log match, not just a successful JVM launch. YAMC is the latest v0.10.1 NeoForge 26.3 release at the time of writing; its downloaded bytes are checked against the GitHub asset SHA-256. `KC13_YAMC_JAR` can point to a local copy; the exact hash is still checked.

## Inspect and clean up

Wait for `OUTPUT/client/ready`, use that run's exact path, and never read or publish its bearer token. The CLI contacts only the verified, PID-owned local YAMC endpoint. It does not enable or edit a shared native MCP entry.

```bash
python3 tools/kc13_yamc.py /tmp/kc13-paired/client panel
python3 tools/kc13_yamc.py /tmp/kc13-paired/client call screen_widgets
python3 tools/kc13_yamc.py /tmp/kc13-paired/client quit
```

`panel` runs `/kc13panel`, verifies the ModularUI screen, scrolls in the clipped viewport and writes original-resolution before/after PNGs and YAMC diagnostics. `sync` exercises `/kc13sync` on a fresh paired run, recording hover, item drag, fluid action/bucket and scroll evidence. YAMC is used first. If YAMC cannot represent an input (held drag) or a custom screen ignores the vanilla synthetic input path, `xdotool` sends real events only to the cookie-authenticated private Xvfb. Inspect the screenshots and authoritative server logs before claiming the interactions passed.

`quit` saves/disconnects and clicks Quit Game. If automation cannot close it, interrupt the launcher; failure cleanup kills only the owned process groups. The temporary dedicated runtime is always removed when the supervisor returns. `server-bind.txt`, `server-properties-input.txt`, `server.log`, `class-load.log`, `forbidden-class-loads.txt`, and `runtime-removed.txt` remain in evidence. The runtime checks both packaged mods actually loaded and rejects any loaded `net.minecraft.client`, `brachy.modularui.client` or YAMC classes. That is a class-load audit, not proof that no client-only type appears in jar bytecode. Client evidence remains private in `OUTPUT/client/`; the token, connect descriptor and X cookie are removed on shutdown.
