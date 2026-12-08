# N35: NeoForge 26.3 non-render core Mixin and AT ledger

Baseline: K2's read-only selector audit of legacy `d57b438ce119`, checked
against the 26.3.0.119 patched game and the active `9ca69db89` port. Legacy
sources and configs remain migration inventory; retirement here refers to
the 26.3 runtime, not the 1.21.1 branch. An existing class is not evidence
that its old selectors still resolve.

## Active production transforms

| Transform | Exact 26.3 target and member | Behavioral check |
| --- | --- | --- |
| `BlockStateAccessor` | `net.minecraft.world.level.block.state.BlockBehaviour$BlockStateBase.mapColor:Lnet/minecraft/world/level/material/MapColor;` | `kc263test:bootstrap` reads the STONE map color through the accessor. This does not port the prospector. |
| `MappedRegistryAccessor` | `net.minecraft.core.MappedRegistry.frozen:Z` | `kc263test:material_foundation` distinguishes K&C closing material registration from the later native freeze. The consumer remains lane 5's. |
| `neoforge.GameDataMixin` | `net.neoforged.neoforge.registries.GameData.getRegistrationOrder()Ljava/util/Set;`, one `new LinkedHashSet` expression | `kc263test:bootstrap` checks observed registry event order and same-path addon vs GT holder binding. This does not change the registry declarations. |
| `ReloadableRecipeRegistryMixin` | `net.minecraft.server.ReloadableServerRegistries.reload(Lnet/minecraft/core/LayeredRegistryAccess;Ljava/util/List;Lnet/minecraft/server/packs/resources/ResourceManager;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;`, one `RegistryDataLoader.load` call | `kc263test:recipe_reload` covers layering and reload behavior. The recipe selector and hook stay with lane 5; N35 only witnesses application. |
| Named AT | `public net.minecraft.world.entity.item.ItemEntity pickupDelay` (`I`) | MDG validates the target; `kc263test:bootstrap` sets delay 37 and reads the actual field. No finality change or other legacy AT. |

The required `gtceu.26.3.mixins.json` is declared once in FML metadata.
Its plugin records `KC263_MIXIN_APPLIED <mixin> -> <target>` in Mixin's
`postApply` callback, using the actual transformed class node. It does not
call `MixinEnvironment.audit()`, which can force-load outstanding classes,
or trigger a resource reload. The verifier requires exactly one witness
for each listed Mixin and rejects a missing, repeated or wrong target. A
witness proves normal application, not behavior; keep the tests above.

## Retired selectors on 26.3

| Legacy selector | 26.3 disposition |
| --- | --- |
| `SidedRedstoneConnectivityMixin` on `RedStoneWireBlock.getConnectingSide(...)` | The old binary class is gone; renamed `RedstoneWireBlock` already delegates to `BlockBehaviour.shouldRedstoneWireConnectTo`. Do not inject at the return or revive the old selector on the renamed class. The hook receives the direction **from the wire to the block**; invert it to ask which face of the receiving block is exposed. The `kc263test:redstone_extension_native` fixture checks actual wire placement and both directions of a neighbor-state change with a perpendicular vanilla repeater so the line/cross fallback cannot fake the result. This proves connectivity only, not machine signal or cover behavior. |
| `InvWrapperMixin` on `net.neoforged.neoforge.items.wrapper.InvWrapper` (`insertItem`/`setStackInSlot`) | Old target removed; current transfer uses the native resource/transaction API. Do not transplant the old insertion hook onto `VanillaContainerWrapper` without the transfer owner's contract. |
| `dev.test.GameTestRegistryMixin` on `net.minecraft.gametest.framework.GameTestRegistry` | Old registry removed. Select the separate test mod's `minecraft:function` test instances by exact `kc263test:*` ID. No legacy override of discovery. |
| `RecipeManagerEarlyMixin` and `RecipeManagerLateMixin` on `RecipeManager.apply(Map, ResourceManager, ProfilerFiller)` and old `byType`/`byName`/`replaceRecipes` | Old selectors are gone. N02's native reloadable registry seam is already active. Lane 5 owns it and the remaining recipe/tag/reload hooks, material registry and catalog (N10–N16); N35 adds no duplicate adapters or production registrations. |

Other inactive non-render selectors remain inventory, not certified ports.
Recheck ore and vein hooks against the material-rule pipeline (N32/N33),
brewing/crafting/ingredient hooks against their codec and recipe consumers,
and entity, block, inventory, loot, tag and packet hooks with their respective
consumers. Render, client and optional integration mixins are outside N35.

## Verification

```sh
bash tools/locked-gradle-263.sh verifyCoreMixinArtifact
bash tools/locked-gradle-263.sh verifyCoreMixinStartup -PgameTestId=kc263test:redstone_extension_native
bash tools/locked-gradle-263.sh verifyGameTests -PgameTestId=kc263test:bootstrap
```

CI also keeps the existing material, recipe and other GameTests. For the
production runtime, use the
[cold packaged smoke](neoforge-26.3.md#check) and then check its captured log:

```sh
python3 tools/verify-263-core-mixins.py startup /path/to/evidence/server.log
```

The archive gate checks the exact active config and classes, the single FML
AT declaration and rule, and absence of legacy configs, a second manifest
registration, a refmap and test-mod content. A packaged boot runs without
the fixture; the GameTest server is where its vanilla behavior is verified.
