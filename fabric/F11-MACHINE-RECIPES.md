# Fabric F11: macerator, extractor and fluid recipe payloads

This slice registers native `gtceu:macerator` and `gtceu:extractor` types, each with its own serializer and default category, and the real `gtceu:macerator_recycling` category. Type metadata follows `GTRecipeTypes` and `GTRecipeCategories` at the F08 projection pin `d57b438ce`. The already supported compressor keeps its registered serializer. This is recipe registry and payload support, not a port of the machines' blocks, operating logic, machine UI, or client recipe viewer integration.

`gtceu:fluid` now participates in a GT recipe's capability maps and packet codec. The native nested JSON shape accepts fluid IDs, tags, lists of alternatives, and the two GT fluid forms `gtceu:components` and `gtceu:int_provider`. Component predicates can match exact or subset components on a Fabric `FluidVariant`; fluid tags are read live, including after reload. Ranged amounts keep their sampled state on per-operation copies and can be collapsed or scaled. Data stores millibuckets, and size checks use Fabric Transfer droplets. Because Fabric normalizes flowing fluids to their source, a recipe specifying only a flowing ID is not interchangeable with one specifying the source. The new fluid packet field preserves selector identity through a registry-aware Fabric codec; it does not implement NeoForge wire compatibility. Other third-party fluid predicates and NeoForge intersection/difference forms are not in this slice.

## Shipped canonical recipes

The six dependency-closed JSON resources have the same IDs and payloads as the native 1.21.1 `93e4982` snapshot. They use only vanilla item and fluid registrations; no GT material, machine, tag or recipe placeholders were added.

| Recipe ID suffix | Native producer |
|---|---|
| `extractor/snowball_extraction`, `extractor/snow_block_extraction` | `SeparationRecipes`: snow to 250 mB and 1,000 mB of water |
| `macerator/macerate_bone`, `macerator/macerate_bone_block`, `macerator/macerate_blaze_rod` | `RecyclingRecipes.registerMaceratorRecycling`: vanilla inputs into bone meal or blaze powder, with the native recycling category |
| `macerator/macerate_melon_block` | `VanillaStandardRecipes`: melon slices and an 85% chance of melon seeds |

Dedicated GameTests use the live recipe manager and vanilla recipe-holder sync. The datapack GameTest enables a recipe override using a ranged, strict component fluid selector with a newly defined tag, reloads after changing the tag from water to lava, then disables the pack and asserts restoration of the shipped recipe. This covers recipe registry and reload semantics, not broad replay of native GT data generation. Remaining machine families, material-dependent recipes, generated recycling/unification parity and GT tank execution are out of scope.
