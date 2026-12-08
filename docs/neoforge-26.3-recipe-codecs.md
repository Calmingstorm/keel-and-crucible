# NeoForge 26.3 machine recipe codecs (N11)

The first registered GT machine recipe types are `gtceu:compressor` and
`gtceu:extractor`. Their default categories and one serializer per type use the
matching names in their respective registries. The active datapack contains two
canonical vanilla-material recipes from `VanillaStandardRecipes` and
`SeparationRecipes`, respectively:

| Recipe | Input | Output | Duration | Tick input |
| --- | --- | --- | --- | --- |
| `gtceu:compressor/sandstone` | 4 sand | 1 sandstone | 300 ticks | 2 V × 1 A |
| `gtceu:extractor/snowball_extraction` | 1 snowball | 250 mB water | 32 ticks | 4 V × 1 A |

`Recipe.DIRECT_CODEC` selects the bound GT serializer using the outer `type`.
The registered payload omits its own `type` and recipe ID. On the wire,
`RecipeHolder.STREAM_CODEC` frames the typed recipe key and `Recipe.STREAM_CODEC`
selects the bound serializer. Registered decoders do not populate recipe or
research indexes. Standalone GT callers instead have a typed disk codec and a
stream codec with explicit type and ID framing. Index writers must take the ID
from the holder and bind it explicitly before inserting a recipe.

## Witness

```sh
bash tools/locked-gradle-263.sh --offline verifyGameTests -PgameTestId=kc263test:recipe_codecs
```

The witness loads both canonical recipes from the native recipe registry and
round-trips them through the vanilla disk and holder stream codecs. A test-only
compressor payload exercises a component-sensitive ingredient, non-default
chance data and rain condition. The network witness uses `ConnectionType.NEOFORGE`
to preserve NeoForge's custom ingredient data. The `gtceu:research_item` test
checks the component's named recipe-type reference against the real compressor
type; it does not establish Assembly Line data-stick compatibility.

This is a codec and data-loading slice. It does not add machine execution,
viewer layouts, a scanner, a full recipe catalog, KubeJS recipe actions, or scoped
client recipe sync. The existing recipe snapshot and reload witness are separate
from these native registrations. See [N16](neoforge-26.3-recipe-viewer.md) for
the first scoped client sync that uses these codecs.
