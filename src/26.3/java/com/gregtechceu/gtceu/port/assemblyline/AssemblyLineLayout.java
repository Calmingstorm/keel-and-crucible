package com.gregtechceu.gtceu.port.assemblyline;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

/** Upright, unflipped layout from the assembly-line controller's RIGHT/UP/BACK pattern. */
public final class AssemblyLineLayout {

    public static final int PAIRS = 17;
    public static final int ROW_OFFSET = 2;
    public static final int BEAM_BOTTOM = -1;
    public static final int BEAM_TOP = 0;
    public static final float BEAM_RADIUS = 0.03f;

    private AssemblyLineLayout() {}

    public static Direction right(Direction front) {
        return front.getClockWise();
    }

    public static AABB bounds(BlockPos pos, Direction front) {
        Direction back = front.getOpposite();
        Direction right = right(front);
        return new AABB(pos).expandTowards(0, BEAM_BOTTOM, 0)
                .expandTowards(back.getStepX() * ROW_OFFSET, 0, back.getStepZ() * ROW_OFFSET)
                .expandTowards(right.getStepX() * (PAIRS - 1), 0, right.getStepZ() * (PAIRS - 1));
    }
}
