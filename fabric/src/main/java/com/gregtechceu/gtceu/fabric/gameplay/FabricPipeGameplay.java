package com.gregtechceu.gtceu.fabric.gameplay;

import com.gregtechceu.gtceu.common.block.LaserPipeBlock;
import com.gregtechceu.gtceu.common.blockentity.LaserPipeBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** The native pipe hooks that have an actual Fabric pipe and tool binding. */
public final class FabricPipeGameplay {

    private FabricPipeGameplay() {}

    public static boolean suppressBlockUse(boolean secondaryUse, Player player, BlockPos pos) {
        if (!secondaryUse || !bypassesSneak(player.getMainHandItem()) || !bypassesSneak(player.getOffhandItem())) {
            return secondaryUse;
        }
        // Restore the cutter's native sneak bypass on pipes only. Ordinary block/menu interaction
        // and vanilla's main-hand/default-block/offhand ordering are otherwise unchanged.
        return !player.level().hasChunkAt(pos) ||
                !(player.level().getBlockState(pos).getBlock() instanceof LaserPipeBlock);
    }

    private static boolean bypassesSneak(ItemStack stack) {
        return stack.isEmpty() || stack.is(LaserPipeBlock.WIRE_CUTTERS);
    }

    public static void onOutputNeighborChange(ServerLevel level, BlockState state, BlockPos pos, BlockPos source) {
        if (state.getBlock() instanceof LaserPipeBlock && level.getBlockEntity(pos) instanceof LaserPipeBlockEntity pipe) {
            var side = Direction.fromDelta(source.getX() - pos.getX(), source.getY() - pos.getY(), source.getZ() - pos.getZ());
            if (side != null) pipe.neighborChanged(side);
        }
    }
}
