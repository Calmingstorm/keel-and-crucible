# Item-pipe persistence gate

This is a save-format test, not permission to upgrade a played world. The
26.3 build does not register the rest of GT and cannot safely open general
GT worlds. Never point these tests at a server or pack save.

## Source of the fixture

The source was a freshly generated, disposable overworld on Minecraft 1.21.1
running the **released** K&C `8.0.0-kc.5` ([CurseForge file 10125861](https://www.curseforge.com/minecraft/mc-mods/keel-and-crucible/files/10125861),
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
