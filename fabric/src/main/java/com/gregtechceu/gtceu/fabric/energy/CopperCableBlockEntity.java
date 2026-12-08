package com.gregtechceu.gtceu.fabric.energy;

import com.gregtechceu.gtceu.fabric.registry.FabricEnergyRouting;

import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

/** Cable contains no energy. Only its one-packet-per-tick routing budget is transactional. */
public final class CopperCableBlockEntity extends BlockEntity {

    private final FabricEuStorage[] ports = new FabricEuStorage[Direction.values().length];
    private final AmpBudget budget = new AmpBudget();

    public CopperCableBlockEntity(BlockPos pos, BlockState state) {
        super(FabricEnergyRouting.TYPE.get(), pos, state);
        for (Direction side : Direction.values()) {
            ports[side.ordinal()] = (voltage, amperage, tx) -> {
                if (!(level instanceof ServerLevel server) || !isOpen(side)) return 0;
                return CopperCableRoutes.insert(server, this, side, voltage, amperage, tx);
            };
        }
    }

    public @Nullable FabricEuStorage port(@Nullable Direction side) {
        return side != null && isOpen(side) ? ports[side.ordinal()] : null;
    }

    boolean isOpen(Direction side) {
        // Revalidate identity, not just block type: a cached port cannot drive a replacement BE.
        return level instanceof ServerLevel && !isRemoved() && level.hasChunkAt(worldPosition) &&
                level.getBlockEntity(worldPosition) == this && CopperCableBlock.isOpen(getBlockState(), side);
    }

    boolean hasAmp(long tick) {
        return budget.usedTick != tick;
    }

    void reserveAmp(long tick, TransactionContext transaction) {
        budget.updateSnapshots(transaction);
        budget.usedTick = tick;
    }

    private static final class AmpBudget extends SnapshotParticipant<Long> {

        private long usedTick = Long.MIN_VALUE;

        @Override
        protected Long createSnapshot() {
            return usedTick;
        }

        @Override
        protected void readSnapshot(Long snapshot) {
            usedTick = snapshot;
        }
    }
}
