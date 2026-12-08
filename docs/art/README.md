# Art clearance for the rewarded pack

Baseline, before the audit: [`aafe479db`](https://github.com/Calmingstorm/keel-and-crucible/tree/aafe479db242ebbda29de33c76dbca9b5a84b9a6). The audit merged at [`bc58c915e`](https://github.com/Calmingstorm/keel-and-crucible/tree/bc58c915ea188290d39fb2d0362171abbb35e794) and is first released in `8.0.0-kc.3` ([`790ca2b63`](https://github.com/Calmingstorm/keel-and-crucible/tree/790ca2b6335dd5b23dce51de8bc2af73d01ff4e9)). Use the **source commit**, not the version string or the build time, to tell these resources from the old ones: a kc.2 JAR built from the baseline `aafe479db` has the old assets; a kc.2 JAR built from `bc58c915e` has the audited ones.

| Audit | What to look for |
| --- | --- |
| [ZedTech and the long-distance pipes](zedtech.md) | Explicit imports, renamed and adapted sprites, shared earlier sources, and how connected tiles were checked. |
| [Named machines and items](machines.md) | Both accelerator modes, engine, pump and pump deck, steam grinder, wooden forms and certificate. A credit for an older design isn't necessarily the source of the image in the fork. |
| [Refreshed, TecTech, material layers and Monocraft](credited.md) | Pinned source packs, exact-file and historical comparisons, layered/material and bitmap font replacements. |
| [Worn equipment and item textures](equipment.md) | Asset-specific terms that differ from the code license; jetpack and suit provenance. |
| [Other historical sources](other.md) | Minecraft copies and palette remaps, GUIs, rendering resources and other leads. |
| [Recordings](audio.md) | Sample origins, tagging evidence and the new sample-free synthesis score. |
| [The Forge 1.20.1 line](forge-1.20.1.md) | What differs on upstream's 1.20.1 branch and how the same clearance was applied there. |

[Replacement manifest](replaced.tsv): one row per changed **runtime** PNG, Ogg or shader, with its old SHA-256. This is also the input to `tools/check-release.py`, which verifies that the JAR ships the checked-in replacement at that path, not the old payload. The full-file hashes are regression checks, not a way to detect cropped, recolored or re-encoded artwork. The family audits above supply the source and licensing evidence. The pump diagram under `docs/content/` is source-only.

![Replaced machines and pipes, rendered in a local Minecraft client](in-world.png)

Rear, left to right: Primitive Pump and Pump Deck, LV World Accelerator, Extreme Combustion Engine. In front are connected bare long-distance item and fluid pipes. This is a native Minecraft screenshot of idle controllers in a disposable NeoForge 21.1.248 development world, not a montage or a test of formed multiblocks.

The [client review evidence](review/README.md) includes the full log for this screenshot, daylight material renders, bloom comparisons, and a recording of a running machine.

**Inactive files still ship.** `textures/block/cover/cover_interface_{computer,energy,fluid,item,machine}_button.png.disabled`, `cover_interface_machine_{off,on}_proxy.png.disabled` in that directory, and `textures/item/clipboard/page.png.enable_me_when_added_fix_size_to_be_power_of_2` are PNGs despite their suffixes. They trace to Modern's `a170ddfbe` import, with subsequent #16 edits to three buttons. No distinct upstream grant was verified for the inherited drawings. [Eight original drafts](../../tools/art/parked_sprites.py) retain the old filenames and dimensions rather than shipping uncleared pixels that Minecraft happens not to load.

The original drawings and sound-design sources are in [`tools/art/`](../../tools/art/). Gradle packages the checked-in resources; it does not regenerate art, download comparison packs or require the art toolchain. The reviewer's before/after sheets are kept separately from the mod and the distributable source tree. Use [NOTICE](../../NOTICE) for the terms shipped to recipients. This review is about this fork's assets, not permission to redistribute Minecraft itself, upstream modpack archives, comparison images or earlier builds.
