package com.gregtechceu.gtceu.fabric.gameplay;

import com.gregtechceu.gtceu.common.block.LaserPipeBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.pattern.BlockInWorld;
import net.minecraft.world.phys.BlockHitResult;

/** Shared by the two vanilla use paths; no event is posted or replayed here. */
public final class FabricBlockUse {

    private FabricBlockUse() {}

    public static InteractionResult useFirst(Player player, ItemStack stack, InteractionHand hand, BlockHitResult hit) {
        if (stack.isEmpty() || !(stack.getItem() instanceof GTUseFirstItem item)) return InteractionResult.PASS;
        if (!player.getAbilities().mayBuild &&
                !stack.canPlaceOnBlockInAdventureMode(new BlockInWorld(player.level(), hit.getBlockPos(), false))) {
            return InteractionResult.PASS;
        }
        var statItem = stack.getItem();
        InteractionResult result = item.onItemUseFirst(stack, new UseOnContext(player, hand, hit));
        if (result.indicateItemUse()) player.awardStat(Stats.ITEM_USED.get(statItem));
        return result;
    }

    public static boolean suppressBlockUse(boolean secondaryUse, Player player, BlockPos pos) {
        if (!secondaryUse) return false;
        var level = player.level();
        boolean laserPipe = level.hasChunkAt(pos) && level.getBlockState(pos).getBlock() instanceof LaserPipeBlock;
        return !bypassesSneak(player.getMainHandItem(), player, pos, laserPipe) ||
                !bypassesSneak(player.getOffhandItem(), player, pos, laserPipe);
    }

    private static boolean bypassesSneak(ItemStack stack, Player player, BlockPos pos, boolean laserPipe) {
        return stack.isEmpty() || (laserPipe && stack.is(LaserPipeBlock.WIRE_CUTTERS)) ||
                (stack.getItem() instanceof GTUseFirstItem item &&
                        item.doesSneakBypassUse(stack, player.level(), pos, player));
    }
}
