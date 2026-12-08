package com.gregtechceu.gtceu.api.pipenet;

import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import org.jetbrains.annotations.Nullable;

/** The live-world read surface of native IPipeNode used by the projected walker. */
public interface PipeTraversalNode {

    BlockEntity self();

    boolean isConnected(Direction side);

    boolean isBlocked(Direction side);

    @Nullable
    default BlockEntity getNeighbor(Direction side) {
        BlockEntity self = self();
        Level level = self.getLevel();
        if (level == null) return null;
        var pos = self.getBlockPos().relative(side);
        return level.isLoaded(pos) ? level.getBlockEntity(pos) : null;
    }
}
