<h1 align="center">Keel &amp; Crucible: A GregTech Fork</h1>

**Keel & Crucible is an independent fork of [GregTech CEu Modern](https://github.com/GregTechCEu/GregTech-Modern) for
[The Wrecked Coast](https://wreckedcoast.calmingstorm.net). Install it instead of, not alongside, GTCEu Modern. Report
bugs to [our issue tracker](https://github.com/Calmingstorm/keel-and-crucible/issues), not upstream.**

The mod id stays `gtceu`, so GregTech's data and KubeJS scripts work unchanged, as do addons whose version ranges
include the fork's version (an addon that accepts `8.0.0` or later loads; one pinned to exactly `8.0.0` doesn't).
This is the Forge 1.20.1 line: it follows upstream's `1.20.1` branch and adds the same changes as the NeoForge 1.21.1
line on `main`.

## Changes from GregTech CEu Modern

Based on GregTech CEu Modern's `1.20.1` branch at
[`6b8af7f`](https://github.com/GregTechCEu/GregTech-Modern/commit/6b8af7f259aad70ec3c19ee56363c6e86165c59d)
(2026-11-21, version 8.0.0). Keel & Crucible's changes, newest first:

- 2026-12-07: `8.0.0-kc.5` releases the fix below and the Forge 1.20.1 line.
- 2026-12-07: GregTech's generated furnace recipes cover materials that other mods add again. GregTech registers
  an addon material's items under the addon's namespace, and the furnace fix had kept only `gtceu` items.
- 2026-12-07 (Forge 1.20.1): the terminal's and the programmed circuit's use on a block work in the release jar. The
  reobfuscation had renamed half of `useOn`'s method family, so `ComponentItem` no longer reached them;
  `ComponentItem` now hosts its panel through ModularUI's `IUIHolder`, and `tools/check-reobf.py` checks every
  release jar.
- 2026-12-07 (Forge 1.20.1): placing a long-distance pipeline endpoint no longer crashes the server. Endpoints
  inherit `getBlockPos`, `getLevel` and `isRemoved` from `BlockEntity`, and the release jar renamed those but not
  `ILDEndpoint`'s; the interface's methods are now defaults that forward to the block entity, and
  `tools/check-reobf.py` also checks methods that a class inherits.
- For addon authors (Forge 1.20.1 only): `ComponentItem` is no longer an `IItemUIHolder`, so `instanceof
  IItemUIHolder` is false for it and an assignment compiled against an earlier jar fails to link. To open or build its
  UI, use it as ModularUI's `IUIHolder<PlayerInventoryGuiData<?>>`, which it implements; to reach the behaviour, take
  the `IItemUIHolder` from `getComponents()`. An `IItemUIHolder` is also an `IInteractionItem`, and the release jar
  can't give `ComponentItem#useOn` both Minecraft's and GregTech's name.
- 2026-12-07: every change below is carried to Minecraft Forge 1.20.1, on upstream's `1.20.1` branch.
- 2026-11-24: `8.0.0-kc.4` releases the fix below.
- 2026-11-24: GregTech's generated recipes are the same on every boot: recycling yields and durations,
  and the concrete solidifier's output (light concrete), no longer depend on iteration order. CI compares
  the live recipes of two fresh JVMs (#9).
- 2026-11-24: `8.0.0-kc.3` releases the asset audit and the two fixes below.
- 2026-11-24: GregTech's sounds show their subtitles: their keys now match the bundled translations (#6).
- 2026-11-24: GregTech's generated furnace and blast-furnace recipes take only GregTech's own items, so a furnace
  that cooked GregTech's item no longer cooks another mod's member of the same tag into GregTech's result (#4).
- 2026-11-24: The [asset audit](docs/art/README.md) replaces borrowed art and sound without verified commercial
  redistribution rights and records the grants for assets retained. This change does not bump the version.
- 2026-11-24: `8.0.0-kc.2` pins the release inputs, packages notices and checks that two clean builds give the
  same release jar. See [reproducibility](docs/reproducibility.md) and [third-party rights](NOTICE).
- 2026-11-23: an energy converter moves no energy, and offers no energy capability for a cable to attach to, while
  `compat.energy.enableFEConverters` is off (upstream only drops its recipes, so a converter placed by command or
  carried in still bridged Forge Energy into GregTech).
- 2026-11-23: its own name, version (`8.0.0-kc.1`), jar name, links and build workflow (the formatting check
  compares against this repository's `main`); upstream's project automation (publishing, labels, issue templates,
  code owners) removed.

## License and credit

GregTech CEu Modern is licensed under the GNU LGPL 3.0, and so is this fork; see [LICENSE](LICENSE). All credit for
GregTech CEu Modern goes to its authors and contributors; their credits are kept below, from upstream's README.

The LGPL covers the fork's code, not every third-party texture, font or nested dependency. See [NOTICE](NOTICE)
for the individual terms. When distributing binaries, provide recipients the corresponding source, including
the build files and exact dependency sources; a link to a private repository is not sufficient. For this fork,
use `git archive --format=tar.gz --prefix=keel-and-crucible/ <release-commit>` rather than the Gradle
`-sources.jar`, which is not a complete buildable tree.

Use the [asset ledger](docs/art/README.md) and the notices **from the release commit**. Earlier kc.2 JARs and
source checkouts still contain the old art; their version string does not distinguish the two. Do not redistribute
before/after review sheets or private source references as part of the pack.

---

## From upstream's README

### [Wiki](https://gregtechceu.github.io/GregTech-Modern/)

### IDE Requirements (when using IntelliJ IDEA)

For contributing to this mod, the [Lombok plugin](https://plugins.jetbrains.com/plugin/6317-lombok) for IntelliJ IDEA is strictly required.  
Additionally, the [Minecraft Development plugin](https://plugins.jetbrains.com/plugin/8327-minecraft-development) is recommended.


## Credited Works (upstream, historical)
- Most textures are originally from [Gregtech: Refreshed](https://modrinth.com/resourcepack/gregtech-refreshed) by @ULSTICK. With some consistency edits and additions by @Ghostipedia.
- Some textures are originally from the **[ZedTech GTCEu Resourcepack](https://github.com/brachy84/zedtech-ceu)**, with some changes made by the community.
- New material item textures by @TTFTCUTS and @Rosethorns.
- Wooden Forms, World Accelerators, and the Extreme Combustion Engine are from the **[GregTech: New Horizons Modpack](https://www.curseforge.com/minecraft/modpacks/gt-new-horizons)**.
- Primitive Water Pump is from the **[IMPACT: GREGTECH EDITION Modpack](https://gt-impact.github.io/#/)**.
- Ender Fluid Link Cover, Auto-Maintenance Hatch, Optical Fiber, and Data Bank Textures are from **[TecTech](https://github.com/Technus/TecTech)**.
- Steam Grinder is from **[GregTech++](https://www.curseforge.com/minecraft/mc-mods/gregtech-gt-gtplusplus)**.
- Certificate of Not Being a Noob Anymore is from **[Crops++](https://www.curseforge.com/minecraft/mc-mods/berries)**.

Report missing credits [to this fork](https://github.com/Calmingstorm/keel-and-crucible/issues), not upstream.
