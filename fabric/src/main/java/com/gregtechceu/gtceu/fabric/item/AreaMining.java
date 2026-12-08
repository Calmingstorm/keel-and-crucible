package com.gregtechceu.gtceu.fabric.item;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.function.Predicate;

public final class AreaMining {

    private AreaMining() {}

    public static Direction hitFace(ServerPlayer player, BlockPos center) {
        if (player.pick(player.blockInteractionRange(), 1, false) instanceof BlockHitResult hit &&
                hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(center)) {
            return hit.getDirection();
        }
        return null;
    }

    public static void mineNeighbors(ServerPlayer player, ItemStack tool, BlockPos center, Direction face,
                                     AreaMiningTool.MiningArea area, float centerHardness,
                                     Predicate<BlockPos> destroyBlock) {
        var level = player.serverLevel();
        var intoFace = face.getOpposite();
        boolean horizontalFace = face.getAxis().isHorizontal();
        var up = horizontalFace ? Direction.UP : player.getDirection();
        var side = (horizontalFace ? face : up).getClockWise();
        // A wall expands up from one row below the center; floors and ceilings are symmetric.
        int bottom = horizontalFace && area.row() > 0 ? -1 : -area.row();
        int top = horizontalFace && area.row() > 0 ? area.row() * 2 - 1 : area.row();
        for (int depth = 0; depth <= area.layer(); depth++) {
            for (int row = top; row >= bottom; row--) {
                for (int column = -area.column(); column <= area.column(); column++) {
                    if (tool.isEmpty() || player.getMainHandItem() != tool) return;
                    if (depth == 0 && row == 0 && column == 0) continue;
                    var pos = center.relative(intoFace, depth).relative(up, row).relative(side, column);
                    if (!level.isInWorldBounds(pos) || !level.hasChunkAt(pos) ||
                            !level.getWorldBorder().isWithinBounds(pos) || !level.mayInteract(player, pos) ||
                            !player.mayUseItemAt(pos.relative(face), face, tool)) continue;

                    var state = level.getBlockState(pos);
                    if (state.isAir() || state.getBlock() instanceof LiquidBlock) continue;
                    float hardness = state.getDestroySpeed(level, pos);
                    if (hardness < 0 || hardness - centerHardness > 8 || !tool.isCorrectToolForDrops(state)) continue;
                    // Each secondary uses the same permission, removal, durability and loot path as the center.
                    if (!destroyBlock.test(pos)) return;
                }
            }
        }
    }
}
