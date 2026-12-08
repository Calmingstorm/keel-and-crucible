package com.gregtechceu.gtceu.port.transfer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.RootCommitJournal;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

import java.util.Objects;

/** Native handler views share speculative state; persistence and redstone see only committed state. */
public final class TransferTankBlockEntity extends BlockEntity {

    public static final int CAPACITY = 4 * FluidType.BUCKET_VOLUME;
    public static final int ENERGY_CAPACITY = 1000;
    public static final int BUCKET_COST = 80;

    private record Contents(FluidResource fluid, int amount, int energy) {}

    private Contents committed = new Contents(FluidResource.EMPTY, 0, 0);
    private Contents staged = committed;

    private final RootCommitJournal notification = new RootCommitJournal(() -> {
        if (!isRemoved()) setChanged();
    });

    private final SnapshotJournal<Contents> journal = new SnapshotJournal<>() {
        @Override
        protected Contents createSnapshot() {
            return staged;
        }

        @Override
        protected void revertToSnapshot(Contents snapshot) {
            staged = snapshot;
        }

        @Override
        protected void onRootCommit(Contents original) {
            if (!staged.equals(committed)) {
                committed = staged;
                // Schedule notification at the tail of the root queue, after the held slot is published.
                try (var notify = Transaction.openRoot()) {
                    notification.updateSnapshots(notify);
                    notify.commit();
                }
            }
        }
    };

    private final ResourceHandler<FluidResource> input = new TankFace(true);
    private final ResourceHandler<FluidResource> output = new TankFace(false);
    private final ExternalTransfer.Endpoint<ResourceHandler<FluidResource>> bucketSource =
            new ExternalTransfer.Endpoint<>(this, () -> fluid(Direction.DOWN));
    private final EnergyHandler power = new EnergyHandler() {
        @Override
        public long getAmountAsLong() { return staged.energy; }

        @Override
        public long getCapacityAsLong() { return ENERGY_CAPACITY; }

        @Override
        public int insert(int amount, TransactionContext transaction) {
            TransferPreconditions.checkNonNegative(amount);
            int accepted = isRemoved() ? 0 : Math.min(amount, ENERGY_CAPACITY - staged.energy);
            if (accepted > 0) change(new Contents(staged.fluid, staged.amount, staged.energy + accepted), transaction);
            return accepted;
        }

        @Override
        public int extract(int amount, TransactionContext transaction) {
            TransferPreconditions.checkNonNegative(amount);
            int extracted = isRemoved() ? 0 : Math.min(amount, staged.energy);
            if (extracted > 0) change(new Contents(staged.fluid, staged.amount, staged.energy - extracted), transaction);
            return extracted;
        }
    };

    TransferTankBlockEntity(BlockPos pos, BlockState state) {
        super(TransferTankBlock.BLOCK_ENTITY.get(), pos, state);
    }

    private void change(Contents next, TransactionContext transaction) {
        journal.updateSnapshots(transaction);
        staged = next;
    }

    public @Nullable ResourceHandler<FluidResource> fluid(@Nullable Direction side) {
        if (isRemoved()) return null;
        if (side == Direction.UP) return input;
        if (side == Direction.DOWN) return output;
        return null;
    }

    public @Nullable EnergyHandler energy(@Nullable Direction side) {
        return !isRemoved() && side != null && side.getAxis().isHorizontal() ? power : null;
    }

    int comparatorSignal() {
        return committed.amount == 0 ? 0 : 1 + 14 * committed.amount / CAPACITY;
    }

    /** One full bucket or nothing, even if the caller commits after a failed attempt. */
    public boolean fillBucket(HeldBucket hand, TransactionContext parent) {
        if (isRemoved() || staged.amount < FluidType.BUCKET_VOLUME) return false;
        try (var exchange = Transaction.open(parent)) {
            int volume = FluidType.BUCKET_VOLUME;
            if (ExternalTransfer.move(bucketSource, hand.endpoint(), volume, exchange) != volume ||
                    power.extract(BUCKET_COST, exchange) != BUCKET_COST) {
                return false;
            }
            exchange.commit();
            return true;
        }
    }

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        if (committed.amount > 0) {
            out.store("fluid", FluidResource.CODEC, committed.fluid);
            out.putInt("amount", committed.amount);
        }
        out.putInt("energy", committed.energy);
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        var fluid = in.read("fluid", FluidResource.CODEC).orElse(FluidResource.EMPTY);
        int amount = fluid.isEmpty() ? 0 : Math.clamp(in.getIntOr("amount", 0), 0, CAPACITY);
        int energy = Math.clamp(in.getIntOr("energy", 0), 0, ENERGY_CAPACITY);
        committed = new Contents(amount == 0 ? FluidResource.EMPTY : fluid, amount, energy);
        staged = committed;
    }

    private final class TankFace implements ResourceHandler<FluidResource> {
        private final boolean canInsert;

        private TankFace(boolean canInsert) { this.canInsert = canInsert; }

        @Override
        public int size() { return 1; }

        @Override
        public FluidResource getResource(int index) {
            Objects.checkIndex(index, size());
            return staged.fluid;
        }

        @Override
        public long getAmountAsLong(int index) {
            Objects.checkIndex(index, size());
            return staged.amount;
        }

        @Override
        public long getCapacityAsLong(int index, FluidResource resource) {
            Objects.checkIndex(index, size());
            return CAPACITY;
        }

        @Override
        public boolean isValid(int index, FluidResource resource) {
            Objects.checkIndex(index, size());
            TransferPreconditions.checkNonEmpty(resource);
            return !isRemoved();
        }

        @Override
        public int insert(int index, FluidResource resource, int amount, TransactionContext transaction) {
            Objects.checkIndex(index, size());
            TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
            if (!canInsert || isRemoved() || (staged.amount != 0 && !staged.fluid.equals(resource))) return 0;
            int accepted = Math.min(amount, CAPACITY - staged.amount);
            if (accepted > 0) change(new Contents(resource, staged.amount + accepted, staged.energy), transaction);
            return accepted;
        }

        @Override
        public int extract(int index, FluidResource resource, int amount, TransactionContext transaction) {
            Objects.checkIndex(index, size());
            TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
            if (canInsert || isRemoved() || !staged.fluid.equals(resource)) return 0;
            int extracted = Math.min(amount, staged.amount);
            if (extracted > 0) {
                int left = staged.amount - extracted;
                change(new Contents(left == 0 ? FluidResource.EMPTY : staged.fluid, left, staged.energy), transaction);
            }
            return extracted;
        }
    }
}
