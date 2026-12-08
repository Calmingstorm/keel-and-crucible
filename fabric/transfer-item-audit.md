# F09 item storage handoff

`TransactionalItemStorage` is loader-owned inventory code, not a registration or a replacement for recipe handling.
`storageFor(side)` is the entry point for the Fabric block lookup. Its policy provider must supply the intersection
of the trait's capability validator/IO, machine auto-output side restrictions and cover rules, including for the
unsided (`null`) query. Return `null` to hide the capability. A retained view still checks current side policy on
every transfer. Full cover-provided replacement capabilities belong in the machine lookup, not the inventory.

The inventory itself is the internal transfer path: it bypasses those side rules but still checks its input filter,
slot limits and stack limits. Index-addressed, iterable and aggregate automation operations all enforce side policy.
Insert merges matching item/component stacks before filling empty slots, as in `GTTransferUtils`; a slot extraction
is capped to one stack even if trusted code restored overstacked contents. `replaceStackInSlot` is the trusted,
transactional setter for intentional replacement, not automation. The native NBT shape (`Size`, `Items`, `Slot`) is
retained; a load keeps the configured slot count and does not fire the gameplay callback.

## Detached stack callers

These are porting instructions, not changes to the canonical NeoForge tree:

| Call site | Fabric migration |
| --- | --- |
| `SpoilUtils.updateHandler` and `NotifiableItemStackHandler.onContentsChanged` | `updateFreshness` can mutate item components. A detached read will not write itself back. Stage the resulting replacement explicitly in the mutation transaction before publishing; do not initialize freshness in an abortable simulation if that operation has world side effects. The final callback is for dirty/listener/sync publication, not for starting a new Fabric transaction. |
| `QuantumChestMachine.createPhantomLockeditemSlot` | It normalizes the phantom lock with `getStackInSlot(0).setCount(1)` inside a contents-changed callback. Normalize before writing the lock instead; do not recursively rewrite it from the notification. Its `ItemCache` stores a separately counted quantity, so do not model that quantity with ordinary fixed-size slots. |
| `CrateMachine.applyImplicitComponents` / `collectImplicitComponents` | `ItemContainerContents.copyInto` currently fills the backing `getStacks()` list directly. Decode into a temporary list and replace slots explicitly on Fabric. For collection, encode snapshots of the slots, not a mutable list. |
| `NotifiableEnergyContainer.dischargeOrRechargeEnergyContainers` | Already follows copy / mutate / write back. The Fabric port must commit the item replacement together with any transactional energy mutation. |
| `MaintenanceHatchPartMachine.consumeDuctTape` | The read checks identity only; consumption is an explicit extraction. No detached-read rewrite required. |
| `ObjectHolderMachine.ObjectHolderStorage`, AE2 export/configuration/delegate handlers | Custom slot policy, virtual counts or externally owned state need explicit transaction-aware adapters. Do not route them through a private array as though it were their authority. |
| `CannerLogic`, `SteamBoilerLogic`, machine/player `FluidUtil` call sites | Use `ContainerItemContext` against the real containing slot plus the appropriate overflow destination. Require replacement or remainder insertion to succeed in the same transaction as the resource move. A constant context discards overflow and is unsuitable for real transfers. Recipe crafting remainders and KubeJS ingredient actions are separate from these item capability exchanges. |

## Notification boundary

One participant per changed slot saves rollback state; one participant per inventory publishes once after a modifying
outer commit. Child commits and aborts do not publish. The owner supplies the callback that marks storage dirty,
invalidates derived state and queues sync/listener work. The dedicated `ItemStorageGameTest` exercises slot/side
policies, aliasing, rollback/dirty timing and a real vanilla water bucket lookup that cannot drain unless it can put
back the empty bucket. Sync in that test is instrumented; it does not prove a live packet or machine attachment.
