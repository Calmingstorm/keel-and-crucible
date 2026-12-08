package com.gregtechceu.gtceu.fabric.transfer.item;

import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StoragePreconditions;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.IntUnaryOperator;

/**
 * K&C's Fabric counterpart to the storage policy of {@code NotifiableItemStackHandler}.
 * Use the inventory itself for trusted transfers, and {@link #storageFor} for automation exposure.
 * All views share slot state and roll back together. Use on the owning game thread.
 */
public final class TransactionalItemStorage implements SlottedStorage<ItemVariant> {

    @FunctionalInterface
    public interface StackFilter {

        /** Tests a detached stack for the amount being offered or extracted from this slot. */
        boolean test(int slot, ItemStack stack);
    }

    /** Directional capability permissions and cover filters, evaluated only for automation. */
    public record SideAccess(boolean insertion, boolean extraction, StackFilter insertFilter,
                             StackFilter extractFilter) {

        public static final SideAccess BOTH = new SideAccess(true, true);
        public static final SideAccess INPUT = new SideAccess(true, false);
        public static final SideAccess OUTPUT = new SideAccess(false, true);
        public static final SideAccess NONE = new SideAccess(false, false);

        public SideAccess(boolean insertion, boolean extraction) {
            this(insertion, extraction, (slot, stack) -> true, (slot, stack) -> true);
        }

        public SideAccess {
            Objects.requireNonNull(insertFilter);
            Objects.requireNonNull(extractFilter);
        }
    }

    private record SlotState(ItemStack stack, ItemVariant variant) {

        private static final SlotState EMPTY = new SlotState(ItemStack.EMPTY, ItemVariant.blank());

        private static SlotState of(ItemStack stack) {
            if (stack.isEmpty()) return EMPTY;
            var copy = stack.copy();
            return new SlotState(copy, ItemVariant.of(copy));
        }

        private static SlotState of(ItemVariant variant, int count) {
            return count == 0 ? EMPTY : new SlotState(variant.toStack(count), variant);
        }
    }

    private final List<SlotData> slots;
    private final StackFilter filter;
    private final Function<@Nullable Direction, @Nullable SideAccess> sidePolicy;
    private final View internal;
    private final View unsided;
    private final View[] sided = new View[Direction.values().length];
    private final SnapshotParticipant<Boolean> commitNotification;
    private long version;

    public TransactionalItemStorage(int slotCount, Runnable contentsChanged) {
        this(slotCount, slot -> Item.ABSOLUTE_MAX_STACK_SIZE, (slot, stack) -> true, side -> SideAccess.BOTH,
                contentsChanged);
    }

    /**
     * The owner supplies the slot limits, inventory input filter and effective side policy (including covers and IO).
     * A {@code null} policy result hides that side; a {@code null} direction queries the unsided capability policy.
     * {@code contentsChanged} is the owner's save-dirty/listener/sync hook, called once per modifying outer commit.
     */
    public TransactionalItemStorage(int slotCount, IntUnaryOperator slotLimit, StackFilter filter,
                                    Function<@Nullable Direction, @Nullable SideAccess> sidePolicy,
                                    Runnable contentsChanged) {
        if (slotCount < 0) throw new IllegalArgumentException("Negative slot count");
        Objects.requireNonNull(slotLimit);
        Objects.requireNonNull(contentsChanged);
        this.filter = Objects.requireNonNull(filter);
        this.sidePolicy = Objects.requireNonNull(sidePolicy);

        var slots = new ArrayList<SlotData>(slotCount);
        for (int slot = 0; slot < slotCount; slot++) {
            int limit = slotLimit.applyAsInt(slot);
            if (limit < 0) throw new IllegalArgumentException("Negative limit for slot " + slot);
            slots.add(new SlotData(slot, limit));
        }
        this.slots = List.copyOf(slots);
        this.internal = new View(null, true);
        this.unsided = new View(null, false);
        for (Direction side : Direction.values()) sided[side.ordinal()] = new View(side, false);

        // One participant for the whole inventory, independent from the per-slot rollback participants.
        this.commitNotification = new SnapshotParticipant<>() {

            @Override
            protected Boolean createSnapshot() {
                return Boolean.TRUE;
            }

            @Override
            protected void readSnapshot(Boolean snapshot) {}

            @Override
            protected void onFinalCommit() {
                version++;
                contentsChanged.run();
            }
        };
    }

    /** Returns an automation view or null if hidden. Previously obtained views recheck policy on transfer. */
    public @Nullable SlottedStorage<ItemVariant> storageFor(@Nullable Direction side) {
        return sidePolicy.apply(side) == null ? null : side == null ? unsided : sided[side.ordinal()];
    }

    /** True for K&C inventory or slot views into the same backing inventory. */
    public static boolean sharesBacking(Storage<ItemVariant> first, Storage<ItemVariant> second) {
        var backing = backingOf(first);
        return backing != null && backing == backingOf(second);
    }

    private static @Nullable TransactionalItemStorage backingOf(Storage<ItemVariant> storage) {
        if (storage instanceof TransactionalItemStorage inventory) return inventory;
        if (storage instanceof View view) return view.owner();
        if (storage instanceof View.Slot slot) return slot.owner();
        return null;
    }

    /** Returns a detached copy; changes must be written back explicitly. */
    public ItemStack getStackInSlot(int slot) {
        return slots.get(slot).state.stack.copy();
    }

    /** Configured slot limit before applying a particular item's stack limit. */
    public int getSlotLimit(int slot) {
        return slots.get(slot).limit;
    }

    /**
     * Trusted replacement for machine internals, not an automation operation. Like the canonical setter, this
     * bypasses filters and limits, for example to restore or normalize a slot with legacy contents.
     */
    public void replaceStackInSlot(int slot, ItemStack stack, TransactionContext transaction) {
        var data = slots.get(slot);
        if (!ItemStack.matches(data.state.stack, stack)) data.set(SlotState.of(stack), transaction);
    }

    /** Matches the canonical CustomItemStackHandler's Size/Items/Slot payload. */
    public CompoundTag serializeNBT(HolderLookup.Provider registries) {
        var phase = Transaction.getLifecycle();
        if (phase == Transaction.Lifecycle.OPEN || phase == Transaction.Lifecycle.CLOSING) {
            throw new IllegalStateException("Cannot save speculative item slots");
        }
        var tag = new CompoundTag();
        var items = new ListTag();
        for (SlotData slot : slots) {
            if (slot.state.stack.isEmpty()) continue;
            var entry = new CompoundTag();
            entry.putInt("Slot", slot.index);
            items.add(slot.state.stack.save(registries, entry));
        }
        tag.putInt("Size", getSlotCount());
        tag.put("Items", items);
        return tag;
    }

    /** Restores contents without publishing a gameplay change or letting saved NBT resize the inventory. */
    public void deserializeNBT(HolderLookup.Provider registries, CompoundTag tag) {
        if (Transaction.getLifecycle() != Transaction.Lifecycle.NONE) {
            throw new IllegalStateException("Cannot load item slots during a transaction");
        }
        SlotState[] loaded = new SlotState[getSlotCount()];
        var items = tag.getList("Items", Tag.TAG_COMPOUND);
        for (int index = 0; index < items.size(); index++) {
            var entry = items.getCompound(index);
            int slot = entry.getInt("Slot");
            if (entry.contains("Slot", Tag.TAG_INT) && slot >= 0 && slot < loaded.length) {
                loaded[slot] = SlotState.of(ItemStack.parse(registries, entry).orElse(ItemStack.EMPTY));
            }
        }

        boolean changed = false;
        for (SlotData slot : slots) {
            var restored = loaded[slot.index] == null ? SlotState.EMPTY : loaded[slot.index];
            if (!ItemStack.matches(slot.state.stack, restored.stack)) {
                slot.state = restored;
                changed = true;
            }
        }
        if (changed) version++;
    }

    @Override
    public int getSlotCount() {
        return slots.size();
    }

    @Override
    public SingleSlotStorage<ItemVariant> getSlot(int slot) {
        return internal.getSlot(slot);
    }

    @Override
    public List<SingleSlotStorage<ItemVariant>> getSlots() {
        return internal.getSlots();
    }

    @Override
    public long insert(ItemVariant resource, long maxAmount, TransactionContext transaction) {
        return internal.insert(resource, maxAmount, transaction);
    }

    @Override
    public long extract(ItemVariant resource, long maxAmount, TransactionContext transaction) {
        return internal.extract(resource, maxAmount, transaction);
    }

    @Override
    public Iterator<StorageView<ItemVariant>> iterator() {
        return internal.iterator();
    }

    @Override
    public long getVersion() {
        if (Transaction.isOpen()) throw new IllegalStateException("Cannot query version during a transaction");
        return version;
    }

    private final class SlotData extends SnapshotParticipant<SlotState> implements StorageView<ItemVariant> {

        private final int index;
        private final int limit;
        private SlotState state = SlotState.EMPTY;

        private SlotData(int index, int limit) {
            this.index = index;
            this.limit = limit;
        }

        private void set(SlotState replacement, TransactionContext transaction) {
            commitNotification.updateSnapshots(transaction);
            updateSnapshots(transaction);
            state = replacement;
        }

        @Override
        protected SlotState createSnapshot() {
            return state;
        }

        @Override
        protected void readSnapshot(SlotState snapshot) {
            state = snapshot;
        }

        @Override
        public long extract(ItemVariant resource, long maxAmount, TransactionContext transaction) {
            // The underlying view identifies the slot; it must not be an unguarded transfer entrypoint.
            StoragePreconditions.notBlankNotNegative(resource, maxAmount);
            return 0;
        }

        @Override
        public boolean isResourceBlank() {
            return state.variant.isBlank();
        }

        @Override
        public ItemVariant getResource() {
            return state.variant;
        }

        @Override
        public long getAmount() {
            return state.stack.getCount();
        }

        @Override
        public long getCapacity() {
            return state.stack.isEmpty() ? limit : Math.min(limit, state.stack.getMaxStackSize());
        }
    }

    private final class View implements SlottedStorage<ItemVariant> {

        private final @Nullable Direction side;
        private final boolean trusted;
        private final List<SingleSlotStorage<ItemVariant>> views;
        private final List<StorageView<ItemVariant>> iteratedViews;

        private View(@Nullable Direction side, boolean trusted) {
            this.side = side;
            this.trusted = trusted;
            List<SingleSlotStorage<ItemVariant>> views = new ArrayList<>(slots.size());
            for (SlotData slot : slots) views.add(new Slot(slot));
            this.views = List.copyOf(views);
            this.iteratedViews = List.copyOf(views);
        }

        private SideAccess access() {
            if (trusted) return SideAccess.BOTH;
            return Objects.requireNonNullElse(sidePolicy.apply(side), SideAccess.NONE);
        }

        private TransactionalItemStorage owner() {
            return TransactionalItemStorage.this;
        }

        @Override
        public int getSlotCount() {
            return views.size();
        }

        @Override
        public SingleSlotStorage<ItemVariant> getSlot(int slot) {
            return views.get(slot);
        }

        @Override
        public List<SingleSlotStorage<ItemVariant>> getSlots() {
            return views;
        }

        @Override
        public boolean supportsInsertion() {
            return !views.isEmpty() && access().insertion;
        }

        @Override
        public boolean supportsExtraction() {
            return !views.isEmpty() && access().extraction;
        }

        @Override
        public long insert(ItemVariant resource, long maxAmount, TransactionContext transaction) {
            StoragePreconditions.notBlankNotNegative(resource, maxAmount);
            if (maxAmount == 0 || !supportsInsertion()) return 0;
            long remaining = maxAmount;
            // Match GTTransferUtils: fill matching stacks first, before taking an empty slot.
            for (var slot : views) {
                if (resource.equals(slot.getResource())) remaining -= slot.insert(resource, remaining, transaction);
                if (remaining == 0) return maxAmount;
            }
            for (var slot : views) {
                if (slot.isResourceBlank()) remaining -= slot.insert(resource, remaining, transaction);
                if (remaining == 0) return maxAmount;
            }
            return maxAmount - remaining;
        }

        @Override
        public long extract(ItemVariant resource, long maxAmount, TransactionContext transaction) {
            StoragePreconditions.notBlankNotNegative(resource, maxAmount);
            if (maxAmount == 0 || !supportsExtraction()) return 0;
            long remaining = maxAmount;
            for (var slot : views) {
                remaining -= slot.extract(resource, remaining, transaction);
                if (remaining == 0) return maxAmount;
            }
            return maxAmount - remaining;
        }

        @Override
        public Iterator<StorageView<ItemVariant>> iterator() {
            return iteratedViews.iterator();
        }

        @Override
        public long getVersion() {
            return TransactionalItemStorage.this.getVersion();
        }

        private final class Slot implements SingleSlotStorage<ItemVariant> {

            private final SlotData data;

            private Slot(SlotData data) {
                this.data = data;
            }

            private TransactionalItemStorage owner() {
                return TransactionalItemStorage.this;
            }

            @Override
            public boolean supportsInsertion() {
                return data.limit > 0 && access().insertion;
            }

            @Override
            public boolean supportsExtraction() {
                return access().extraction;
            }

            @Override
            public long insert(ItemVariant resource, long maxAmount, TransactionContext transaction) {
                StoragePreconditions.notBlankNotNegative(resource, maxAmount);
                SideAccess policy = access();
                if (maxAmount == 0 || !policy.insertion || data.limit == 0) return 0;
                if (!data.isResourceBlank() && !resource.equals(data.getResource())) return 0;
                int offered = (int) Math.min(maxAmount, Integer.MAX_VALUE);
                ItemStack incoming = resource.toStack(offered);
                int room = Math.min(data.limit, incoming.getMaxStackSize()) - data.state.stack.getCount();
                if (room <= 0 || (!trusted && !policy.insertFilter.test(data.index, incoming.copy())) ||
                        !filter.test(data.index, incoming)) return 0;
                int inserted = Math.min(room, offered);
                data.set(SlotState.of(resource, data.state.stack.getCount() + inserted), transaction);
                return inserted;
            }

            @Override
            public long extract(ItemVariant resource, long maxAmount, TransactionContext transaction) {
                StoragePreconditions.notBlankNotNegative(resource, maxAmount);
                SideAccess policy = access();
                if (maxAmount == 0 || !policy.extraction || !resource.equals(data.getResource())) return 0;
                ItemStack current = data.state.stack;
                // The canonical single-slot handler returns at most one stack, even from overstacked contents.
                int extracted = (int) Math.min(maxAmount, Math.min(current.getCount(), current.getMaxStackSize()));
                if (!trusted && !policy.extractFilter.test(data.index, current.copyWithCount(extracted))) return 0;
                data.set(SlotState.of(resource, current.getCount() - extracted), transaction);
                return extracted;
            }

            @Override
            public boolean isResourceBlank() {
                return data.isResourceBlank();
            }

            @Override
            public ItemVariant getResource() {
                return data.getResource();
            }

            @Override
            public long getAmount() {
                return data.getAmount();
            }

            @Override
            public long getCapacity() {
                return data.getCapacity();
            }

            @Override
            public StorageView<ItemVariant> getUnderlyingView() {
                return data;
            }

            @Override
            public long getVersion() {
                return TransactionalItemStorage.this.getVersion();
            }
        }
    }
}
