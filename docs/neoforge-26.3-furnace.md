# 26.3 material cooking (N14 slice)

`MaterialCookingRecipes` contributes native cooking recipes to the N12 generated-data
layer on each load. It looks up the exact item in the material/prefix registration
table, never an input tag or a preferred unification stack. The recipe remains in
the `gtceu` namespace, with an addon's material namespace inside the recipe path.
Datapacks can still override the generated recipes by ID through the N12 layer.

Molybdenum is the first dependency-closed raw-ore witness in this slice. Its
declaration retains the original ingot, liquid, ore/byproduct, color, icon,
element, flags, and rotor data. The ingot prefix and liquid storage come from
N10b. The original lead and red alloy rows require material properties and
dependencies that are still missing; no synthetic equivalents are registered in
the product.

* `kc263test:furnace_capture`: checks
  `gtceu:smelting/smelt_raw_molybdenum_ore_to_ingot` and
  `gtceu:blasting/smelt_raw_molybdenum_ore_to_ingot`. It cooks raw molybdenum,
  then switches the same furnace to a vanilla clay ball in the same ore tag.
  The second output must come from vanilla `minecraft:brick`. The test addon
  contributes tag membership, not a replacement vanilla recipe.
* `kc263test:furnace_namespace`: checks
  `gtceu:smelting/smelt_dust_molybdenum_to_ingot` and
  `gtceu:smelting/kc263test/smelt_dust_molybdenum_to_ingot`. The same-name
  addon material is test-only, but its forms and recipe come from the actual
  registration and generation paths. The test records the loaded GT cooking
  recipes as sorted `N14_COOKING` lines and verifies their direct ingredients.

This does not port ore-block/purified-ore cooking, blast-temperature/hot-ingot
processing, or recycling/unification parity. The 1.21.1 `RecyclingRecipeTest`
and kc.4 allocation behavior are not validated by these GameTests.
