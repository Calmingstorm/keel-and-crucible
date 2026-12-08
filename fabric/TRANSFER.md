# Fabric storage (F09)

This packet ships the storage and lookup code, not the machine registrations. GameTest block and entity providers live
only in the test mod. Once a machine block-entity type exists in the registry, its owner can publish the trait's
storage through `FluidStorage.SIDED` and `ItemStorage.SIDED`; return `null` when its effective IO or cover policy hides
the face. Do not register a fallback that exposes every machine's internal inventory. Production machine attachment,
client sync and save/reload of actual machines are outside the present fixture evidence.

- `TraitStorage` uses the `fluid-storage.json` projection of the canonical tank trait, listener and leaf. The
  source-pin check runs on every build; the generated ledger is `build/projection-fluid-storage/ledger.json`. The
  persisted unit is still whole mB. Snapshots belong to the backing tanks, not to a lookup result.
- `TransactionalItemStorage` provides slot views with detached stacks and live side/slot policies. Pass the owner's
  dirty/listener/sync callback when constructing it. Use `ContainerItemContext` for the real slot or hand when applying
  item fluid/container operations, not a detached stack whose replacement has nowhere to go.
- `TransferLookups` uses Fabric's public block and item endpoints. Its `Neighbor` is caller-owned, bound to a world,
  position and direction. It caches Fabric's provider and block entity, not the returned storage, and checks that the
  target chunk is loaded before querying. Recreate it on a facing/world change. Entity extensions use K&C's typed
  lookups, with an item fallback for vanilla inventories. These entity IDs are not a Fabric-wide convention.
- K&C push/pull calls use `AdjacentTransfer`, with the neighbor queried on the opposing face. Fluid moves round down
  and retry the exact shared whole-mB amount in a nested transaction. A third-party stock mover may still stall at a
  fractional boundary; it must not lose any fluid. The bridge cannot detect overlap through arbitrary third-party
  storage wrappers. Only pass distinct backing inventories to it.
- Final-commit callbacks run in Fabric's outer-closing phase. Publish dirtiness and sync only then; defer follow-up
  transactions to the next server tick. Do not serialize speculative state.

See the [fluid](transfer-audit.md) and [item](transfer-item-audit.md) call-site audits for the special tanks and deferred
machine integrations.
