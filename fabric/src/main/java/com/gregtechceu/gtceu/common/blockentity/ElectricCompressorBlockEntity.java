package com.gregtechceu.gtceu.common.blockentity;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.machine.MachineDefinition.Work;
import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;
import com.gregtechceu.gtceu.api.registry.registrate.builder.MachineBuilder.Bindings;
import com.gregtechceu.gtceu.common.block.CompressorBlock;
import com.gregtechceu.gtceu.fabric.energy.FabricEuStorage;

import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

/** The LV compressor's native EU receiver, independent of FE converter settings. */
public final class ElectricCompressorBlockEntity extends CompressorBlockEntity {

    public static final int VOLTAGE = (int) GTValues.V[GTValues.LV];
    public static final int CAPACITY = VOLTAGE * 64;

    private final InputBus energy = new InputBus();

    public ElectricCompressorBlockEntity(Bindings<ElectricCompressorBlockEntity> bindings, BlockPos pos, BlockState state) {
        super(bindings.entityType(), pos, state);
    }

    public FabricEuStorage energyStorage(@Nullable Direction side) { return energy; }

    @Override
    protected boolean allowsItemInput(@Nullable Direction side) {
        // Native default item output direction is the rear; EU can still enter there.
        return side != getBlockState().getValue(CompressorBlock.FACING).getOpposite();
    }

    @Override
    protected boolean hasPower(int amount) { return energy.stored >= amount; }

    @Override
    protected void consumePower(int amount) { energy.stored -= amount; }

    @Override
    protected int maxPowerCost() { return VOLTAGE; }

    public static @Nullable Work nonPerfectOverclock(MachineDefinition definition, int duration, EnergyStack cost) {
        // OC_NON_PERFECT has no applicable overclock at LV: an ULV recipe loses its first overclock,
        // and an LV recipe is already at the machine's tier. Tier admission uses total EU/t.
        long voltage = GTValues.V[definition.tier()];
        if (cost.voltage() < 1 || cost.voltage() > voltage || cost.amperage() < 1 ||
                cost.amperage() > voltage / cost.voltage()) return null;
        return new Work(duration, (int) cost.getTotalEU());
    }

    @Override
    protected String powerCostKey() { return "EuPerTick"; }

    @Override
    protected String failedPowerChecksKey() { return "FailedPowerChecks"; }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putLong("StoredEu", energy.stored);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        energy.stored = Math.clamp(tag.getLong("StoredEu"), 0, CAPACITY);
    }

    private record InputState(long stored, long lastInputTick) {}

    private final class InputBus extends SnapshotParticipant<InputState> implements FabricEuStorage {

        private long stored;
        private long lastInputTick = Long.MIN_VALUE;

        @Override
        public long insert(long voltage, long amperage, TransactionContext tx) {
            // All six sides and every caller share one whole packet per tick. A stale port cannot charge
            // an unloaded or replaced block entity. Overvoltage fails closed until hazards are ported.
            if (!(level instanceof ServerLevel server) || isRemoved() || !server.hasChunkAt(worldPosition) ||
                    server.getBlockEntity(worldPosition) != ElectricCompressorBlockEntity.this ||
                    voltage <= 0 || voltage > VOLTAGE || amperage <= 0 || voltage > CAPACITY - stored) return 0;
            long tick = server.getGameTime();
            if (lastInputTick == tick) return 0;
            updateSnapshots(tx);
            stored += voltage;
            lastInputTick = tick;
            return 1;
        }

        @Override
        public long getStoredEu() { return stored; }

        @Override
        public long getCapacityEu() { return CAPACITY; }

        @Override
        protected InputState createSnapshot() { return new InputState(stored, lastInputTick); }

        @Override
        protected void readSnapshot(InputState snapshot) {
            stored = snapshot.stored();
            lastInputTick = snapshot.lastInputTick();
        }

        @Override
        protected void onFinalCommit() { setChanged(); }
    }
}
