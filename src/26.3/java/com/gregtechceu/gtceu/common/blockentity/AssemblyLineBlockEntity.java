package com.gregtechceu.gtceu.common.blockentity;

import com.gregtechceu.gtceu.port.assemblyline.AssemblyLineLayout;
import com.gregtechceu.gtceu.port.assemblyline.AssemblyLineRegistration;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public final class AssemblyLineBlockEntity extends BlockEntity {

    public static final int SWEEP_TICKS = 120;
    private static final long IDLE = -1;
    private static final String VISUAL_START_TICK = "visual_start_tick";

    private long visualStartTick = IDLE;

    public AssemblyLineBlockEntity(BlockPos pos, BlockState state) {
        super(AssemblyLineRegistration.CONTROLLER_ENTITY.get(), pos, state);
    }

    // The recipe multiblock is not yet ported. Redstone drives the server-owned animation projection.
    public void updatePower(ServerLevel level) {
        boolean powered = level.hasNeighborSignal(worldPosition);
        if (powered != isAnimating()) {
            visualStartTick = powered ? level.getGameTime() : IDLE;
            setChanged();
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    public boolean isAnimating() {
        return visualStartTick != IDLE;
    }

    public float renderProgress(float partialTick) {
        if (level == null || isRemoved() || !isAnimating()) return 0;
        // Subtract before conversion so old worlds do not lose fractional tick precision.
        float elapsedTicks = (level.getGameTime() - visualStartTick) + partialTick;
        return Mth.clamp(elapsedTicks / SWEEP_TICKS, 0, 1) * AssemblyLineLayout.PAIRS;
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        visualStartTick = Math.max(IDLE, input.getLongOr(VISUAL_START_TICK, IDLE));
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (isAnimating()) output.putLong(VISUAL_START_TICK, visualStartTick);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag update = new CompoundTag();
        update.putLong(VISUAL_START_TICK, visualStartTick);
        return update;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
