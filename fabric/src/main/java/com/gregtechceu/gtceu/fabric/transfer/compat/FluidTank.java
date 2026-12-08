package com.gregtechceu.gtceu.fabric.transfer.compat;

import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;

import java.util.Objects;
import java.util.function.Predicate;

/** F02 leaf. Internal state is whole mB; abort silently restores owned state. */
public class FluidTank extends SnapshotParticipant<FluidStack> implements IFluidHandler {
    private final int capacity;
    private Predicate<FluidStack> validator;
    private FluidStack fluid = FluidStack.EMPTY;

    public FluidTank(int capacity) { this(capacity, ignored -> true); }

    public FluidTank(int capacity, Predicate<FluidStack> validator) {
        if (capacity < 0) throw new IllegalArgumentException("negative capacity");
        this.capacity = capacity;
        this.validator = Objects.requireNonNull(validator);
    }

    protected void onContentsChanged() {}
    @Override protected FluidStack createSnapshot() { return fluid.copy(); }
    @Override protected void readSnapshot(FluidStack snapshot) { fluid = snapshot; }

    public final FluidStack getFluid() { return fluid.copy(); }
    public final int getCapacity() { return capacity; }
    public final int getFluidAmount() { return fluid.getAmount(); }
    public final boolean isFluidValid(FluidStack stack) { return validator.test(stack.copy()); }

    public final void setValidator(Predicate<FluidStack> filter) {
        outsideTransaction();
        validator = Objects.requireNonNull(filter);
    }

    public void setFluid(FluidStack stack) {
        outsideTransaction();
        writeChecked(stack);
    }

    private void writeChecked(FluidStack stack) {
        if (stack.getAmount() > capacity) throw new IllegalArgumentException("tank capacity exceeded");
        fluid = stack.isEmpty() ? FluidStack.EMPTY : stack.copy();
    }

    protected static final void outsideTransaction() {
        if (Transaction.isOpen()) throw new IllegalStateException("legacy tank mutation during Fabric transaction");
    }

    /** Subclasses must opt in after reviewing any side effects and snapshot requirements. */
    public boolean supportsFabricTransactions() { return getClass() == FluidTank.class; }

    /** Pure operation policy; these hooks must not mutate a tank or cause side effects. */
    protected boolean supportsFill() { return true; }
    protected boolean supportsDrain() { return true; }

    public final boolean canFabricInsert() { return supportsFabricTransactions() && supportsFill(); }
    public final boolean canFabricExtract() { return supportsFabricTransactions() && supportsDrain(); }

    private void verifyContext(FluidAction action, TransactionContext tx, CommitNotification commit) {
        Objects.requireNonNull(action);
        if (tx == null) {
            if (action.execute()) outsideTransaction();
        } else if (!supportsFabricTransactions() || Transaction.getCurrentUnsafe() != tx || commit == null || !action.execute()) {
            throw new IllegalStateException("expected a supported tank and the active Fabric transaction for execution");
        }
    }

    private void beforeWrite(TransactionContext tx, CommitNotification commit) {
        if (tx != null) {
            updateSnapshots(tx);
            commit.updateSnapshots(tx);
        }
    }

    @Override public final int fill(FluidStack stack, FluidAction action) { return fill(stack, action, null, null); }

    public final int fill(FluidStack stack, FluidAction action, TransactionContext tx, CommitNotification commit) {
        verifyContext(action, tx, commit);
        return supportsFill() ? fillChecked(stack, action, tx, commit) : 0;
    }

    /** For legacy self-refill only. Ignores external fill policy, not validation or the transaction guard. */
    protected final int fillInternal(FluidStack stack, FluidAction action) {
        verifyContext(action, null, null);
        return fillChecked(stack, action, null, null);
    }

    private int fillChecked(FluidStack stack, FluidAction action, TransactionContext tx, CommitNotification commit) {
        if (stack.isEmpty() || !isFluidValid(stack) ||
                (!fluid.isEmpty() && !FluidStack.isSameFluidSameComponents(stack, fluid))) return 0;
        int moved = Math.min(stack.getAmount(), capacity - fluid.getAmount());
        if (moved > 0 && action.execute()) {
            beforeWrite(tx, commit);
            fluid = stack.copyWithAmount(Math.addExact(fluid.getAmount(), moved));
            if (tx == null) onContentsChanged();
        }
        return moved;
    }

    @Override public final FluidStack drain(FluidStack stack, FluidAction action) { return drain(stack, action, null, null); }

    public final FluidStack drain(FluidStack stack, FluidAction action, TransactionContext tx, CommitNotification commit) {
        verifyContext(action, tx, commit);
        if (stack.isEmpty() || !FluidStack.isSameFluidSameComponents(stack, fluid)) return FluidStack.EMPTY;
        return drainAmount(stack.getAmount(), action, tx, commit);
    }

    @Override public final FluidStack drain(int amount, FluidAction action) {
        verifyContext(action, null, null);
        return drainAmount(amount, action, null, null);
    }

    private FluidStack drainAmount(int requested, FluidAction action, TransactionContext tx, CommitNotification commit) {
        if (requested < 0) throw new IllegalArgumentException("negative drain");
        if (!supportsDrain()) return FluidStack.EMPTY;
        int moved = Math.min(requested, fluid.getAmount());
        if (moved == 0) return FluidStack.EMPTY;
        FluidStack result = fluid.copyWithAmount(moved);
        if (action.execute()) {
            beforeWrite(tx, commit);
            int left = fluid.getAmount() - moved;
            fluid = left == 0 ? FluidStack.EMPTY : fluid.copyWithAmount(left);
            if (tx == null) onContentsChanged();
        }
        return result;
    }

    @Override public final int getTanks() { return 1; }
    @Override public final FluidStack getFluidInTank(int tank) { return getFluid(); }
    @Override public final int getTankCapacity(int tank) { return getCapacity(); }
    @Override public final boolean isFluidValid(int tank, FluidStack stack) { return isFluidValid(stack); }

    public final CompoundTag writeToNBT(HolderLookup.Provider registries, CompoundTag tag) {
        outsideTransaction();
        if (!fluid.isEmpty()) {
            tag.put("Fluid", FluidStack.CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), fluid).getOrThrow());
        } else {
            tag.remove("Fluid");
        }
        return tag;
    }

    public final void readFromNBT(HolderLookup.Provider registries, CompoundTag tag) {
        outsideTransaction();
        writeChecked(tag.contains("Fluid") ? FluidStack.CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE),
                tag.get("Fluid")).getOrThrow() : FluidStack.EMPTY);
    }
}
