# F13 access rules on Fabric 1.21.1

This is the disposition of access rules for the admitted code, not a blanket conversion of the root or NeoForge userdev access transformers. Widening everything would hide new projection dependencies and make later ports harder to review.

| Native dependency | Fabric disposition |
| --- | --- |
| `CraftingInput(int, int, List)` | Existing narrow common access widener; `DummyCraftingInput` needs the constructor. Kept and covered by `BootstrapGameTest`. |
| `BucketItem.content`, `LiquidBlock.fluid` | No widening. `GTBucketItem` and `MaterialFluidBlock` retain their own source. For a live world state, use `BlockState.getFluidState()` and check `Fluid.isSame` for source/flowing identity. The bucket target mixin never accesses the private vanilla field or changes vanilla buckets. |
| `UseOnContext` extended constructor and `getHitResult` | Prefer the public hand-based constructor, or pass the real `BlockHitResult` into the call-site hook. A subclass can use the protected constructor for a deliberately supplied stack. Do not open the context for all callers. |
| `DamageSources.source` | Resolve the damage-type holder from the level registry and use the public `DamageSource` constructor with the actual direct/causing entities where needed. `GTDamageTypes` contains the registered identities. |
| `LivingEntity.breakItem`, `ItemEntity.pickupDelay`, `Entity.setSharedFlag` | Use the public break notification/equipment APIs and item pickup-delay methods where they express the needed operation. If later parity needs a specific private value or flag, add an accessor at the consuming hook, not a public mutator for all code. |
| `ExperienceOrb.value`, all-entities `ServerLevel.getEntities()`, `ShapedRecipe.pattern` | Do not widen for unported native call sites. Prefer the orb value API, bounded level queries, and the recipe's existing Fabric-side constructor/codec data. |
| `ServerGamePacketListenerImpl.aboveGroundTickCount`, `Boat.DATA_ID_TYPE`, `ResourceKeyArgument.resolveKey` | Jetpack, custom boat and command paths do not justify shipping these rules yet. Review at the consuming boundary. |
| Datagen loot/model/worldgen helpers, `ModelBakery` generator/model access, external AE2 `Blocks.always/never` | Not item/fluid runtime hooks. Retain existing projection/client boundaries; decide any renderer/provider access with the corresponding port. |

`F13BucketGameTest` exercises the actual server bucket-use path against a registered test-only container that accepts real GT oil. It checks accepted placement, refusal without consumption or adjacent placement, and the original adjacent water-bucket path. Existing material-fluid tests cover world flow, collection, vaporization and transactional bucket storage. The fixture is not a port of native drums, canners or pump machines.
