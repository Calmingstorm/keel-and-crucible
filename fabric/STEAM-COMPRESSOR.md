# K15: Bronze Steam Compressor on Fabric 1.21.1

This slice implements the native low-pressure compressor (`gtceu:lp_steam_compressor`)
as a block, block item and ticking block entity. It uses the existing production
F08 `gtceu:compressor` recipe type and reads the live server recipe manager, so new
work after datapack reload sees the current recipes. An already-started job saves
its selected output, duration and steam rate so a save/reload neither eats its
inputs again nor changes that job under it.

- A deterministic single input and output, 16 buckets of steam capacity, all six
  faces through the F09 transactional item and fluid lookups. Automation can insert
  ingredients, extract products and insert `#c:steam`, with no steam extraction.
- The native sandstone recipe consumes four sand, then spends two mB of steam per
  processing tick for 600 LP ticks before producing one sandstone. An unavailable
  output or first tick's steam prevents consumption. Mid-cycle starvation retains
  the job and inputs; progress above zero regresses to one and steam checks back off.
- The vent defaults to the rear. An obstructed vent permits the first cycle, but
  must clear before another starts. Venting uses the existing native heat damage
  type; active and idle blockstates use native bronze casing and compressor art.
- F08 projects the primary `gtceu:steam` gas, native texture and bucket into this
  build. Hydrogen and oxygen material chemistry are not projected here. Recipe EU
  fields provide the steam conversion rate; no energy capability is registered.

This is an **automation slice**, not a survival progression port. The native
crafting recipe needs small bronze fluid pipes that are not registered on Fabric;
the native steam boiler and ModularUI machine panel are not part of this change.
Place the block via its item or commands and use Fabric Transfer automation. The
rear vent is fixed relative to the front in this slice. The
[projected machine definition](MACHINE-PROJECTION.md) owns its real registry
bindings, native all-axis facing, and the rear vent model selector. Only deterministic recipes with
one item input, one item output, and one LV-or-lower per-tick EU input used as steam
are supported. Recipes with other capability IO, conditions, chances or parallel
processing are not run by this block.

The four dedicated Fabric `SteamCompressorGameTest` cases cover LP timing and
transactional IO, startup and in-flight starvation, full output and vent/persistence.
The pinned NeoForge suite has no canonical compressor-specific case. The dedicated
native witness ([source and instructions](tools/native/K15.md)) runs against the same real machine and
recipe, independent of the Fabric port; these new tests do not replace any of
F17's 193 canonical registrations. Use `build verifyGameTests` for the Fabric gate
and `tools/verify_steam_compressor_snapshots.py` to compare scoped live registry
and tag evidence against the native cold, reload and restored phases.

`tools/test_steam_compressor_assets.py` checks that the Fabric blockstate mapping
resolves to the corresponding native idle/working geometry, with the original
texture and animation bytes. It is not an in-game client/render validation.
