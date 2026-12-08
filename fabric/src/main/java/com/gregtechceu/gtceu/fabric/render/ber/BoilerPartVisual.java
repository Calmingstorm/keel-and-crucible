package com.gregtechceu.gtceu.fabric.render.ber;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Objects;

/** Large-boiler fire is an authored chunk-model swap, not a BER or a vanilla fire block. */
public record BoilerPartVisual(BlockState casing, BlockState idleFirebox, BlockState activeFirebox) {

    public BoilerPartVisual {
        Objects.requireNonNull(casing);
        Objects.requireNonNull(idleFirebox);
        Objects.requireNonNull(activeFirebox);
    }

    /** relativeDown is resolved by the controller orientation (incl. up/roll and mirror) before publication. */
    public BlockState stateFor(BlockPos controller, BlockPos part, Direction relativeDown, boolean working) {
        return inFireboxLayer(controller, part, relativeDown) ? working ? activeFirebox : idleFirebox : casing;
    }

    public static boolean inFireboxLayer(BlockPos controller, BlockPos part, Direction relativeDown) {
        var axis = relativeDown.getAxis();
        return controller.relative(relativeDown).get(axis) == part.get(axis);
    }
}
