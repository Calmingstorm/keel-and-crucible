# 26.3 native material storage blocks

This tranche uses the elemental Bismuth declaration from main `35b1af9b5`
verbatim: `.ingot(1)`, liquid at 545 K, colors `5fdddd` and `517385`, and
the Metallic icon set. Phosphorus is dust-only and intentionally does not
get a block. The native `block` prefix admits ingots, gems, or materials
with `FORCE_GENERATE_BLOCK`; it represents nine material units and keeps
the `%s_block` IDs. This port registers storage only for core materials.

`gtceu:bismuth_block` is registered with its matching `MaterialBlockItem`,
the iron-block properties template, the pickaxe and material harvest tags,
and the shared and material-specific `c:storage_blocks` block and item tags.
Registrate generates the self-drop loot table. The block and inventory models
use two tinted layers from the pinned main art. Metallic inherits Dull for
storage, while Shiny uses its own matching layers. The primary and secondary
layers stay separate, with render layers inferred from sprite transparency
in 26.3.

The declaration also produces the native Bismuth dust and ingot forms and
its non-placeable liquid source, flowing fluid, and bucket. The ingot and
storage IDs are `gtceu:bismuth_ingot` and `gtceu:bismuth_block`. Compression
recipes and a creative tab are outside this tranche.

| Live `gtceu` registry | Merged fluid batch | With Bismuth storage |
| --- | ---: | ---: |
| Blocks | 8 | 9 |
| Items | 179 | 185 |
| Fluids (source and flowing) | 264 | 266 |
| NeoForge fluid types | 132 | 133 |
| Fluid buckets | 132 | 133 |
| Materials | 188 | 189 |
| Data component types | 2 | 2 |
| Creative tabs | 1 | 1 |

`kc263test:material_storage` checks material and registry identity, loaded
tags, placement, the actual loot table, and the lack of a Phosphorus block.
The pinned fluid manifest and `material_forms` include the 545 K Bismuth
family, bringing the totals to 39 gases and 94 liquids. The archive gate
checks the solid forms, including the two tinted storage layers, ingot
model, self-drop loot, and shared storage and mining tags.
`verifyRegistrateDatagen` compares the generated blockstate, item definition,
loot, and tags with the checked-in output along with the other generated data.
