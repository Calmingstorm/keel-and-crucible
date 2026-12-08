# Fabric 1.21.1 dependencies

Build this directory with Java 21 and `./gradlew clean build verifyGameTests`.
Install these five **separate** remapped mods into `mods/`:

| Mod | Artifact |
| --- | --- |
| Keel & Crucible | `build/libs/keel-and-crucible-fabric-1.21.1-8.0.0-kc.4.jar` |
| ModularUI | `modularui/build/libs/modularui-fabric-1.21.1-3.3.1-kc.1.jar`, built from brachy's exact `3.3.1-20261114.051318-8` sources |
| Toma Configuration | [CurseForge Fabric 3.1.1 for Minecraft 1.21.1](https://www.curseforge.com/minecraft/mc-mods/configuration/files/6779572) or the [byte-identical Modrinth file](https://modrinth.com/mod/configuration/version/TaKZNDVf); Gradle tests use the equivalent Repsy Maven Fabric artifact |
| Fabric API | `0.116.19+1.21.1` |
| Team Reborn Energy | [Fabric Maven `teamreborn:energy:4.1.0`](https://maven.fabricmc.net/teamreborn/energy/4.1.0/energy-4.1.0.jar) (MIT); use the Transfer API already provided by Fabric API |

For the eventual Fabric 1.21.1 CurseForge upload, declare project slug `configuration` (project `444699`) as a `requiredDependency` on that file. The relationship is project-level, not file-level; the verified install artifact is file `6779572`, `configuration-fabric-1.21.1-3.1.1.jar`, SHA-256 `75afb459040f5d4b3b5d6aaa19f3296d11c344faaaeae85677b4f7984d066242`. Do not substitute the Forge/NeoForge file or embed Configuration in the K&C jar.

Loader 0.16.14 and Java 21 are the tested build baseline. For development the
separate ModularUI jar comes from the `modularui` project; do not install both a
dev jar and the remapped jar. Configuration is an external dependency: neither
the Fabric jar nor the ModularUI jar redistributes it. Mod Menu is optional;
the build deliberately excludes the upstream POM's transitive runtime libs.
Do not add the unmodified NeoForge MUI binary, a second Configuration artifact,
or any snapshot alias. SHA-256 values are in `dependency-pins.json`.

Only EvalEx (Apache-2.0) is nested inside ModularUI. Fabric API manages its
own nested modules. `verifyDependencyGraph` walks the exact remapped install
including nested descriptors, rejects duplicate IDs and `provides` aliases,
and checks separation and included license/notice files. `NOTICE-FABRIC`, the
inherited `NOTICE`, and the library's own notices explain redistribution.

## Replace or rebuild ModularUI

Use `./gradlew :modularui:build` to build a substitute from the checked-in
projection and adapter sources. The build fetches and checks the pinned source
artifact, then emits the projected source under `modularui/build/projection/`.
Patch the projection or adapter source as needed. Replace the single MUI jar in
`mods/` with the modified compatible, remapped jar; it must retain the
`modularui` ID and APIs expected by the application. K&C need not be rebuilt.
For distribution, preserve `LICENSE`, `COPYING` and notices and publish the
exact corresponding source and build material with the binaries. Before a
public release, verify the installation channel can deliver this separate jar
and document replacement there. No file has been published by this task.

## Registry handoff to F08

Use the native `FabricRegistrations` facade to declare namespaced vanilla IDs
and bind deferred suppliers in explicit dependency order during common init.
The upstream Registrate fork is not a drop-in replacement: it uses Porting Lib
registry holders and data maps and adds competing nested Fabric datagen
candidates. This facade is not the full GTRegistrate builder API. F08 owns
shipping gameplay registrations, custom registries, creative tabs, and tag
parity. The block/item fixture is only in the dedicated GameTest source set.

The Configuration proof uses the source-pinned K&C schema and real YAML disk
reload in the disposable GameTest run directory. It is not a proof of admin
permissions, config synchronization or MUI's separate options persistence.
F01's fixed ModularUI defaults and omitted optional integrations remain.
