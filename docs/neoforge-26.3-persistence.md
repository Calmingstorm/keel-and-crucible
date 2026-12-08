# Item-pipe persistence gate

This is a save-format test, not permission to upgrade a played world. The
26.3 build does not register the rest of GT and cannot safely open general
GT worlds. Never point these tests at a server or pack save.

## Source of the fixture

The source was a freshly generated, disposable overworld on Minecraft 1.21.1
running the **released** K&C `8.0.0-kc.5` ([CurseForge file 10125861](https://www.curseforge.com/minecraft/mc-mods/keel-crucible-a-gregtech-fork/files/10125861),
SHA-256 `8fb9ec211b6a59395e0d0cfd1781bf0badbfa00e2ee89feba90f41b684ecf1f4`).
It ran in an isolated network namespace, with authentication enabled and no
players. The two pipes share a `gtceu:item_pipe` block entity type:

| Position | Block | connections | blockedConnections | paintingColor |
| --- | --- | ---: | ---: | ---: |
| 8, -59, 8 | `gtceu:tin_small_item_pipe` | 32 (east) | 0 | -1 |
| 9, -59, 8 | `gtceu:tin_normal_item_pipe` | 16 (west) | 0 | -1 |

Both had an empty `cover` compound. After a flushed save and clean shutdown,
the SHA-256 of the archived `world/` was
`e5ebe74ea0a98ed73b8e449cb2fa7fe5370cb94781d0272dff105245c4a13bd6`.
The flat overworld file is `world/data/gtceu_item_pipe_net.dat`,
`DataVersion:3955`. It contains one network with two active nodes at the above
positions, openings 32 and 16, both pointing to property index 0
(`Resistance:4096`, `Rate:0.5f`). These are observations from the released
game, not intended values used to construct a replacement save.

## What is imported

`ManagedSyncBlockEntity` reads legacy flat data through 26.3 Value I/O.
The pipe interprets the three integer fields in the table; opaque custom
data (including covers and frames) is retained on disk, not broadcast in the
client update. Chunk metadata, data components and attachments belong to
the platform. Keeping opaque bytes does not implement covers or framing.

On level load, only the flat `gtceu_item_pipe_net.dat` for that dimension
is considered. The old locations are `data/` in the world root, `DIM-1/`,
`DIM1/`, or the custom dimension directory. The new overworld target is
`world/dimensions/minecraft/overworld/data/gtceu/item_pipe_net.dat`.
Vanilla's upgrade moved the fixture's chunks but left the GT flat file in
place. The port validates node positions, property indices and values, and
keeps list order and extra payload fields. The target uses the current
`DataVersion`; the source is never marked, moved or rewritten.

The importer creates a complete temporary file in the destination directory,
then publishes a hard link without replacing anything. A valid existing
target wins even when its contents have diverged. Malformed files are
reported, not replaced by an empty network. Inspection limits are 32 MiB
file size, 64 MiB accounted NBT, depth 64. A filesystem that does not
support the hard link is rejected rather than using an overwrite-prone
fallback. A consumer should not create an empty default after an import
error. The decoded network is a read-only topology, not a routing engine.

## Reproduce the checks

`kc263test:persistence` loads both real archived BE compounds and the exact
172-byte `.dat` from `src/gameTest/resources/k19/`. It checks registry binding,
managed accessors, save/load of a non-default edit, the narrow update payload,
and a synthetic malformed field. It runs the real import against temporary
files, loads the result with Minecraft's `SavedDataStorage`, flushes dirty
state, opens a fresh storage and checks both nodes and their shared property.
Missing, corrupt, already-imported and divergent-target paths are distinct.
Run `verifyGameTests -PgameTestId=kc263test:persistence` using the branch's
locked Gradle helper in a loopback-only namespace for local server runs.

The separate packaged-server gate restored the original complete `world/`
backup under its own server directory and started the mod JAR without the
test mod. At both clean stops, the Anvil chunk and the namespaced network
were inspected. The two connection masks, all other released BE values and
the complete `data` payload matched. The second process recognized the
existing target and left its bytes unchanged. No general existing-world
compatibility, live rendering/sync, pipe transfer, machine inventory or
other saved-data stem is covered.
