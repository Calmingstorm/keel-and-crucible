# NeoForge 26.3 runtime recipe generation (N12)

Each startup or reload builds a fresh, temporary pack in the N02
`ReloadableServerRegistries` hook, immediately before `RegistryDataLoader`
loads the native reloadable registries. The order, from lowest to highest
priority, is:

1. **Generated recipes.** The equivalent of main's `Pack.Position.BOTTOM`.
2. **Selected packs, in native order.** A winning file replaces the generated
   file, including when its NeoForge condition is false. A false condition
   skips the recipe rather than rediscovering a lower-priority file.
3. **Exact GT masks.** The pre-freeze equivalent of main's removal from the
   winning raw file map. The existing TNT recipe and its vanilla unlock
   advancement stay masked, even if a selected pack replaces them.

The generated files are not installed as static resources or exposed in
`/datapack list`. The pack view borrows the selected packs for that registry
load; Minecraft owns and closes them. A generation error goes through the
same failed-future cleanup path as a registry decode error.
NeoForge's `neoforge:recipe_priorities.json` still orders distinct matching
recipes in the finalized manager; it does not change which pack wins an ID.

## Generated content and extension

* `gtceu:shaped/rubber_sign_stick` keeps the N02 sign recipe unchanged.
* `gtceu:compressor/sandstone` and `gtceu:extractor/snowball_extraction` keep
  the [N11 recipe IDs and payloads](neoforge-26.3-recipe-codecs.md), with no
  duplicate static JSON. The recipes are built from the native items, fluid,
  and GT serializers.
* `gtceu:shaped/small_dust_assembling_<material>` (2×2) and
  `gtceu:shaped/tiny_dust_assembling_<material>` (3×3) follow main's
  `MaterialRecipeHandler`. Each produces one registered dust from the matching
  incoming item tag. Only admitted GT materials with both registered forms
  participate; disabled material recipes and empty or absent ingredient tags
  are skipped. No strict-size inverse, packer, or implicit addon rows are added.

After the built-in writers, `GTRecipePack.Generate` fires synchronously on the
NeoForge game bus. Its `registries()` supplies the incoming registry lookup for
constructing recipes; `hasItems(TagKey<Item>)` checks staged membership rather
than the still-bound contents of a named tag holder. `add(Identifier, Recipe<?>)`
encodes with the native recipe codec. Duplicate IDs within one attempted
generation are rejected, not resolved by listener order. A selected pack with
the same ID is an override, not a generation error. Do not retain the event or
publish gameplay caches from it: this load can still fail.

## Invalidation and witness

The N02 snapshot is published from the installed `RecipeManager` at startup
and on global datapack sync only. A rejected attempt leaves the previous manager
and snapshot in use. A successful reload replaces the active snapshot wholesale;
the next attempt never reads old recipe files. Snapshots hold native recipe
holders, not deep copies of compound data or bound tags. Typed machine lookup,
proxy recipe derivation, and client sync are separate slices.

`kc263test:recipe_reload` covers startup, tag replacement and clearing, pack
overrides, NeoForge match priority, exact TNT masking, a false condition, a namespaced game-bus recipe,
repeated reload without duplicate accumulation, and recovery after both a
malformed recipe and a duplicate generation submission. `kc263test:recipe_codecs`
continues to check native N11 payloads and their disk/stream framing.
