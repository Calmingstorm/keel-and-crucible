# 26.3 native prefix recycling (N14 slice)

Reference: exact main `35b1af9b5a93baf8b7f2beecd681721cafab24d0`, in
`RecyclingRecipeHandler`, `RecyclingRecipes`, and `RecyclingRecipeTest`. The
kc.4 determinism change is `3293efd9a42f3942b8886470e2ca9de96251dfb8`.
The 26.3 base is furnace preview `e3099a753`, with the merged fluid catalog
and the live native storage preview `ccee7ab34`. The two previews together
also make Molybdenum eligible for the existing native storage-block generator.

On each N12 generated-data load, the handler takes real core dust, ingot,
and storage block forms from their registration tables. It sorts inputs by
full item registry ID, as kc.4 does for its registered material-info inputs.
Each admitted output is a single material, so there is no output-slot tie
or composite material allocation in this subset. Ordinary datapacks can
still override these recipes by ID.

* Grinding takes an exact ingot or storage block and returns the corresponding
  native dust at main's default 1.0 yield and 2 EU/t. A block is nine material
  units. Full dust does not grind back into itself.
* Simple extraction takes one full dust, ingot, or storage block with a
  registered primary fluid. It uses the specific material tag, not the parent
  tag, and checks the incoming tag view. An absent/empty tag falls back to the
  exact native item. Output is 144 mB per material unit at main's default yield
  and 30 EU/t. Both paths derive duration from the registered material mass.
* `kc263test:recycling` follows main's practice of pinning exact guaranteed
  payloads and durations as well as comparing boots. Its only added alias is
  a test-addon tag entry for the existing same-name Molybdenum ingot: the
  native extractor accepts that alias, but native grinding does not.

Not ported: the concrete/advanced-cover witnesses, composite `ItemMaterialInfo`
resolution and allocation, general unification preference/ignored suppliers,
secondary materials, arc recycling, EBF/magnetic processing, recycling config
wiring, or Macerator machine blocks. No substitute material data or static
production recipe fixtures are installed.

To check determinism, run `verifyGameTests -PgameTestId=kc263test:recycling`
twice in separate JVMs with a different empty absolute `-PrecipeSnapshotDir`
each time, then byte-compare their `recipes-1.jsonl` files. The GameTest task
clears the world and XML before each boot. The full JSONL comes from the live
recipe manager; it includes other recipes and is not comparable to the old
1.21.1 codec output.
