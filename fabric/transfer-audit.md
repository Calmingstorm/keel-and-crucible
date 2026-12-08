# F09 fluid storage: detached-stack audit and special leaves

Canonical input reviewed: NeoForge tree on `33cb420a2558cd4e189dac0a7ece0488ed3c48de` (F05 merge).
Follow-up to the F02 recommendation in `F02-transfer-result.md`. Fabric's owned tank envelopes are mutable values,
but a read never lends out a mutable reference to tank state. A setter or a transfer must publish its own change.
This does not change NeoForge.

The review followed `getFluid()`, `getFluidInTank()`, `getLockedFluid()`, `getStored()`, `getContents()`, and
`getStorages()` from the fluid trait/tank into native call sites: direct mutations, local/array aliases, callees
that receive those aliases, simulated and executed drain results, and overriding implementations. Most `getFluid()`
matches are instead a `FluidStack`'s immutable fluid identity or a material factory, not reads of the tank envelope.

| Canonical location | Dependency and F09 disposition |
| --- | --- |
| `api/misc/LockableFluidTank#setLocked` | **Write through getter:** truncates `lockedFluid.getFluid()` after `setFluid`. Fabric lock stores an explicit one-mB copy with the original components, validates every occupied slot before installing a filter, and notifies only after that final state exists. `setLockedFluid` is the phantom-slot setter; `getLockedFluid` is a detached marker, not a slot to mutate. Existing incompatible contents clear a previous lock as in the native phantom listener. A setter cannot change the lock inside a transaction. |
| `common/machine/multiblock/part/FluidHatchPartMachine` | Phantom widget writes the native marker tank; multi-hatch replacement already uses `setFluidInTank`. Bind the Fabric lock through the explicit setter when the UI/machine is ported; do not expose its marker to mutable UI APIs. Recipe-ingredient filtering, priority, persistence, and client sync are not exercised by the F09 adapter. |
| `ReservoirHatchPartMachine.InfiniteWaterTank` | **Special dispatch:** both legacy and explicit Fabric fills refuse external input even after a drain. Ordinary leaf snapshots cover extraction, per-slot extraction, and nested abort. Refill uses the leaf's guarded internal path, outside transfers; depletion is real until the refill tick. Contents are not saved/loaded. The actual machine timer, subscription, and working-state logic are not part of the F09 binding. |
| `common/pipelike/fluidpipe/PipeTankList#fill`, `FluidPipeBlockEntity#checkAndDestroy`/`destroyPipe` | **Write through getter/callee:** growing a nonempty channel mutates `tank.getFluid()`; the hazard path can then change the amount further. The empty-channel branch also passes its setter's input to that path. F10 must assign resulting amount explicitly and defer world damage, block removal, particles and receive-side state to commit. F09 does not bind a fluid-pipe storage or change hazard semantics. `distributeFluid` reads a snapshot and already drains through the handler, but the pair of legacy calls is not an atomic move. |
| `api/cover/filter/SimpleFluidFilter#initFluidStorageSlots`/`setMaxStackSize` | **Array alias:** the phantom tank and `matches` share a stack on assignment or notification, and clamping mutates `matches` entries in place. A UI/cover port needs explicit replacements of the phantom slot and matching configuration plus deliberate capacity changes, not a mutated snapshot. `FilteredFluidTank` delegates to its filter predicate; the general F09 trait predicate works without that machine/UI wrapper. |
| `FluidHandlerList`, `IOFluidHandlerList`, `FluidHandlerDelegate`, `ModifiableFluidHandlerWrapper`, `common/machine/trait/FluidTankProxyTrait`, `LDFluidEndpointMachine.FluidHandlerWrapper` | Forward views or operations; not automatic transactional adapters. `ModifiableFluidHandlerWrapper#setFluidInTank` simulates then uses explicit drain/fill. Proxy/wrapper ports must carry the transaction to the backing storage, not replay legacy writes on commit. |
| `common/machine/storage/QuantumTankMachine.FluidCache`, `CreativeTankMachine.InfiniteCache`, `api/misc/virtualregistry/entries/VirtualTank` | Distinct unbound storage types, not F02 leaves. Quantum stores a variant marker and a `long` count (and has a void mode); Creative's native view returns its private configured marker directly and its drain can report a cycle's output regardless of the requested amount. A future adapter must snapshot its actual fields, detach variant reads and obey Fabric request bounds, rather than route through a regular int-capacity leaf. VirtualTank needs its own owner/persistence binding. Item quantum storage already gets a copy and writes the updated item component explicitly; it is a separate item path. |
| `integration/ae2/slot/ExportOnlyAEFluidList.FluidStorageDelegate` (including the stocking list) and `integration/ae2/machine/MEOutputHatchPartMachine.FluidStorageDelegate` | Detached reads alone cannot help: import delegates drain AE slots, while output delegates mutate the AE buffer and fire its callback. No AE2 registration or optional library is loaded for those delegates in F09. Unreviewed leaf subclasses do not inherit transactional opt-in, so a generic adapter cannot silently route them into the wrong backing field. The eventual AE2 port must snapshot/roll back real AE state and honor the output hatch's `IO.NONE` capability. |

Other paths inspected: recipe grouping reads amount and variant from `getContents()` without mutating entries;
`OverlayedTankHandler` mutates copies of its own simulation entries; native `NotifiableFluidTank` mutates request
copies and drained results, not backing getter stacks. Detectors, scanners/placeholders, renderers, Jade, recipe
container checks, `LargeMinerMachine`, and pipe tooltips only inspect returned values. `DrumMachine` uses an explicit
setter for replacement. Module and hatch copying use explicit destination writes. Lighter, pump/regulator and steam
accessors read or copy the fluid and use explicit transfer operations to change it. The ModularUI implementation
itself is external to this canonical source review; native widget behavior is not a claim of this packet.

Direct Fabric GameTests exercise exact component lock matching, detached markers, notification order/cadence,
reservoir fill refusal and refill, nested rollback and rejection of an unknown leaf. These tests do not attach
native machines and do not stand in for world-save or packet-sync coverage.

Each projected leaf has one owning trait. A second `TraitStorage` view of the same trait can participate in the
same transaction, but a distinct trait cannot claim the same leaf and replace its commit listener.
