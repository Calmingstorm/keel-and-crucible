package com.gregtechceu.gtceu.fabric.render.ber;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.material.Fluids;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Fabric projection of the three main fluid-area trait layouts. No machine or recipe registration. */
public enum StockFluidAreaLayout {
    PRIMITIVE_BLAST_FURNACE,
    LARGE_CHEMICAL_BATH,
    LARGE_MIXER;

    /** Use when publishing a formed controller state; the recipe argument is ignored for the fixed-lava furnace. */
    public FluidAreaRenderState project(boolean formed, boolean active, Direction front, Direction up, boolean flipped,
                                        FluidVariant recipeFluid) {
        return FluidAreaRenderState.project(formed, active, formed ? offsets(front, up, flipped) : Set.of(),
                front, up, flipped, List.of(), this == PRIMITIVE_BLAST_FURNACE ? FluidVariant.of(Fluids.LAVA) :
                        FluidVariant.blank(), recipeFluid, FluidAreaRenderState.PlaneStyle.STOCK);
    }

    /** Controller-relative offsets in world axes, from GTMachineInstanceFactories / PrimitiveBlastFurnaceMachine. */
    public Set<BlockPos> offsets(Direction front, Direction up, boolean flipped) {
        Direction back = front.getOpposite();
        if (this == PRIMITIVE_BLAST_FURNACE) return Set.of(BlockPos.ZERO.relative(back));
        Direction upwards = FluidAreaRenderState.Face.UP.worldDirection(front, up, flipped);
        Direction left = FluidAreaRenderState.Face.LEFT.worldDirection(front, up, flipped);
        Direction right = FluidAreaRenderState.Face.RIGHT.worldDirection(front, up, flipped);
        boolean bath = this == LARGE_CHEMICAL_BATH;
        BlockPos center = BlockPos.ZERO.relative(upwards, bath ? 1 : 3);
        var offsets = new LinkedHashSet<BlockPos>();
        for (int row = 0; row < (bath ? 5 : 3); row++) {
            center = center.relative(back);
            if (bath || row % 2 == 0) offsets.add(center);
            offsets.add(center.relative(left));
            offsets.add(center.relative(right));
        }
        return Set.copyOf(offsets);
    }
}
