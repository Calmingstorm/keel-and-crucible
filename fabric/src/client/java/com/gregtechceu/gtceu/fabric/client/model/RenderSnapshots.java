package com.gregtechceu.gtceu.fabric.client.model;

import com.gregtechceu.gtceu.fabric.render.BlockRenderSnapshot;

import net.fabricmc.fabric.api.blockview.v2.FabricBlockView;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Fabric port: worker-safe reads and the client-thread entry point for model invalidation. */
public final class RenderSnapshots {

    private RenderSnapshots() {}

    public static BlockRenderSnapshot get(BlockAndTintGetter view, BlockPos pos) {
        Object renderData = ((FabricBlockView) view).getBlockEntityRenderData(pos);
        return renderData instanceof BlockRenderSnapshot snapshot ? snapshot : BlockRenderSnapshot.EMPTY;
    }

    /** Call on the client thread after publishing a changed snapshot, not before and not on each client tick. */
    public static void invalidate(ClientLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        // blockChanged dirties sections that sample this position, including diagonal CTM neighbors at Y/X/Z borders.
        // setBlocksDirty(pos, old, new) is not interchangeable: it can skip identical vanilla blockstates.
        level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS | Block.UPDATE_IMMEDIATE);
    }
}
