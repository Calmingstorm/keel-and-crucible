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

- 2026-11-23: an energy converter moves no energy, and offers no energy capability for a cable to attach to, while
  `compat.energy.enableFEConverters` is off (upstream only drops its recipes, so a converter placed by command or
  carried in still bridged Forge Energy into GregTech).
- 2026-11-23: its own name, version (`8.0.0-kc.1`), jar name, links and build workflow (the formatting check
  compares against this repository's `main`); upstream's project automation (publishing, labels, issue templates,
  code owners) removed.

## License and credit

GregTech CEu Modern is licensed under the GNU LGPL 3.0, and so is this fork; see [LICENSE](LICENSE). All credit for
GregTech CEu Modern goes to its authors and contributors; their credits are kept below, from upstream's README.

---

## From upstream's README

### [Wiki](https://gregtechceu.github.io/GregTech-Modern/)

### IDE Requirements (when using IntelliJ IDEA)

For contributing to this mod, the [Lombok plugin](https://plugins.jetbrains.com/plugin/6317-lombok) for IntelliJ IDEA is strictly required.  
Additionally, the [Minecraft Development plugin](https://plugins.jetbrains.com/plugin/8327-minecraft-development) is recommended.


## Credited Works
- Most textures are originally from [Gregtech: Refreshed](https://modrinth.com/resourcepack/gregtech-refreshed) by @ULSTICK. With some consistency edits and additions by @Ghostipedia.
- Some textures are originally from the **[ZedTech GTCEu Resourcepack](https://github.com/brachy84/zedtech-ceu)**, with some changes made by the community.
- New material item textures by @TTFTCUTS and @Rosethorns.
- Wooden Forms, World Accelerators, and the Extreme Combustion Engine are from the **[GregTech: New Horizons Modpack](https://www.curseforge.com/minecraft/modpacks/gt-new-horizons)**.
- Primitive Water Pump is from the **[IMPACT: GREGTECH EDITION Modpack](https://gt-impact.github.io/#/)**.
- Ender Fluid Link Cover, Auto-Maintenance Hatch, Optical Fiber, and Data Bank Textures are from **[TecTech](https://github.com/Technus/TecTech)**.
- Steam Grinder is from **[GregTech++](https://www.curseforge.com/minecraft/mc-mods/gregtech-gt-gtplusplus)**.
- Certificate of Not Being a Noob Anymore is from **[Crops++](https://www.curseforge.com/minecraft/mc-mods/berries)**.

See something we forgot to credit? Reach out to us on Discord, or open an issue and ask for appropriate credit, we will happily mark it here
