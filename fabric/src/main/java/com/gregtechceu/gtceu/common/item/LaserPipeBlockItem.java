package com.gregtechceu.gtceu.common.item;

import com.gregtechceu.gtceu.common.block.LaserPipeBlock;
import com.gregtechceu.gtceu.common.blockentity.LaserPipeBlockEntity;

import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Preserves click-to-connect in GT6 mode, including the normal pipe-face placement grid. */
public final class LaserPipeBlockItem extends BlockItem {

    public LaserPipeBlockItem(LaserPipeBlock block, Properties properties) {
        super(block, properties);
    }

    @Override
    public BlockPlaceContext updatePlacementContext(BlockPlaceContext context) {
        var level = context.getLevel();
        Direction face = context.getClickedFace();
        var base = context.getClickedPos().relative(face.getOpposite());
        if (!level.isLoaded(base) || !level.getBlockState(base).is(getBlock())) return context;
        var hit = new BlockHitResult(context.getClickLocation(), face, base, false);
        var targetSide = LaserPipeBlock.gridSide(hit);
        if (targetSide == face) return context;
        var target = base.relative(targetSide);
        if (level.isLoaded(target) && level.isEmptyBlock(target)) {
            return new BlockPlaceContext(level, context.getPlayer(), context.getHand(), context.getItemInHand(),
                    new BlockHitResult(hit.getLocation(), targetSide, base, false));
        }
        return context;
    }

    @Override
    protected boolean placeBlock(BlockPlaceContext context, BlockState state) {
        if (!super.placeBlock(context, state)) return false;
        var level = context.getLevel();
        if (!level.isClientSide && level.getBlockEntity(context.getClickedPos()) instanceof LaserPipeBlockEntity pipe) {
            pipe.connectOnPlacement(context.getClickedFace().getOpposite());
        }
        return true;
    }
}
