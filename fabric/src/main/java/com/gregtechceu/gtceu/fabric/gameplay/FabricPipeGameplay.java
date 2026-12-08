package com.gregtechceu.gtceu.fabric.gameplay;

import com.gregtechceu.gtceu.common.block.LaserPipeBlock;
import com.gregtechceu.gtceu.common.blockentity.LaserPipeBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** The native pipe hooks that have an actual Fabric pipe and tool binding. */
public final class FabricPipeGameplay {

    private FabricPipeGameplay() {}

    public static void onOutputNeighborChange(ServerLevel level, BlockState state, BlockPos pos, BlockPos source) {
        if (state.getBlock() instanceof LaserPipeBlock && level.getBlockEntity(pos) instanceof LaserPipeBlockEntity pipe) {
            var side = Direction.fromDelta(source.getX() - pos.getX(), source.getY() - pos.getY(), source.getZ() - pos.getZ());
            if (side != null) pipe.neighborChanged(side);
        }
    }
}
