package com.gregtechceu.gtceu.fabric.energy;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.fabric.gameplay.FabricMachineBlockEntity;
import com.gregtechceu.gtceu.fabric.registry.FabricEnergyConverters;

import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;
import team.reborn.energy.api.EnergyStorage;

/** The persistent unit is EU. Sided views never retain an authorization or a conversion ratio. */
public final class EnergyConverterBlockEntity extends FabricMachineBlockEntity {

    public static final long VOLTAGE = GTValues.V[GTValues.LV];
    public static final long CAPACITY = VOLTAGE * 16;
    private final Buffer buffer = new Buffer();

    public EnergyConverterBlockEntity(BlockPos pos, BlockState state) {
        super(FabricEnergyConverters.TYPE.get(), pos, state);
    }

    private boolean available(Direction side) {
        return side != null && FabricEnergyCompat.convertersEnabled() && level != null && !isRemoved() &&
                level.hasChunkAt(worldPosition) && level.getBlockEntity(worldPosition) == this;
    }

    private boolean feToEu() {
        return getBlockState().getValue(EnergyConverterBlock.FE_TO_EU);
    }

    private Direction front() {
        return getBlockState().getValue(EnergyConverterBlock.FACING);
    }

    private boolean euInput(Direction side) {
        return available(side) && !feToEu() && side != front();
    }

    private boolean feInput(Direction side) {
        return available(side) && feToEu() && side != front();
    }

    @Nullable
    public FabricEuStorage euPort(Direction side) {
        if (!available(side) || feToEu() != (side == front())) return null;
        return new FabricEuStorage() {
            @Override
            public long insert(long voltage, long amps, TransactionContext tx) {
                if (!euInput(side) || voltage <= 0 || voltage > VOLTAGE || amps <= 0 ||
                        CAPACITY - buffer.eu < voltage || buffer.inputTick == level.getGameTime()) return 0;
                buffer.updateSnapshots(tx);
                buffer.inputTick = level.getGameTime();
                buffer.eu += voltage;
                return 1;
            }

            @Override
            public long getStoredEu() { return available(side) ? buffer.eu : 0; }

            @Override
            public long getCapacityEu() { return available(side) ? CAPACITY : 0; }
        };
    }

    @Nullable
    public EnergyStorage fePort(Direction side) {
        if (!available(side) || feToEu() == (side == front())) return null;
        return new EnergyStorage() {
            @Override
            public boolean supportsInsertion() { return feInput(side); }

            @Override
            public boolean supportsExtraction() { return false; }

            @Override
            public long insert(long limit, TransactionContext tx) {
                if (!feInput(side) || limit <= 0) return 0;
                int ratio = FabricEnergyCompat.ratio(true);
                long received = Math.min(CAPACITY - buffer.eu, limit / ratio);
                if (received == 0) return 0;
                buffer.updateSnapshots(tx);
                buffer.eu += received;
                return received * ratio;
            }

            @Override
            public long extract(long max, TransactionContext tx) { return 0; }

            @Override
            public long getAmount() { return available(side) ? buffer.eu * FabricEnergyCompat.ratio(feToEu()) : 0; }

            @Override
            public long getCapacity() { return available(side) ? CAPACITY * FabricEnergyCompat.ratio(feToEu()) : 0; }
        };
    }

    public long storedEu() { return buffer.eu; }

    public void serverTick() {
        Direction side = front();
        if (!available(side) || buffer.eu == 0 || buffer.outputTick == level.getGameTime()) return;
        var target = worldPosition.relative(side);
        if (!level.hasChunkAt(target)) return;
        try (var tx = Transaction.openOuter()) {
            long consumed;
            if (feToEu()) {
                var eu = FabricEuStorage.SIDED.find(level, target, side.getOpposite());
                if (eu == null || buffer.eu < VOLTAGE || eu.insert(VOLTAGE, 1, tx) != 1) return;
                consumed = VOLTAGE;
            } else {
                var fe = EnergyStorage.SIDED.find(level, target, side.getOpposite());
                if (fe == null) return;
                consumed = FabricEnergyCompat.insertQuanta(fe, FabricEnergyCompat.ratio(false),
                        Math.min(VOLTAGE, buffer.eu), tx);
                if (consumed == 0) return;
            }
            buffer.updateSnapshots(tx);
            buffer.eu -= consumed;
            buffer.outputTick = level.getGameTime();
            tx.commit();
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putLong("Energy", buffer.eu);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        buffer.eu = Math.clamp(tag.getLong("Energy"), 0, CAPACITY);
    }

    private record Snapshot(long eu, long inputTick, long outputTick) {}

    private final class Buffer extends SnapshotParticipant<Snapshot> {
        private long eu;
        private long inputTick = Long.MIN_VALUE;
        private long outputTick = Long.MIN_VALUE;

        @Override
        protected Snapshot createSnapshot() { return new Snapshot(eu, inputTick, outputTick); }

        @Override
        protected void readSnapshot(Snapshot snapshot) {
            eu = snapshot.eu();
            inputTick = snapshot.inputTick();
            outputTick = snapshot.outputTick();
        }

        @Override
        protected void onFinalCommit() { setChanged(); }
    }
}
