package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.fabric.render.ber.BoilerPartVisual;
import com.gregtechceu.gtceu.fabric.render.ber.TankRenderState;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;

public final class TankBoilerProjectionGameTest implements FabricGameTest {

    @GameTest(template = EMPTY_STRUCTURE)
    public void tankWindowAndLongAmounts(GameTestHelper helper) {
        var water = FluidVariant.of(Fluids.WATER);
        var lava = FluidVariant.of(Fluids.LAVA);
        var blank = FluidVariant.blank();
        long capacity = 64_000L * FluidConstants.BUCKET;
        var partial = new TankRenderState(Direction.NORTH, Direction.UP, water, 3 * capacity / 8,
                capacity, lava, false, false);
        helper.assertTrue(partial.displayedFluid().equals(water), "Stored variant wins over lock");
        helper.assertTrue(partial.displayedAmount() == 24_000_000 && partial.fill() == .375f, "64M-mB display");
        helper.assertTrue(Math.abs(partial.window().maxY() - .415f) < .00001f &&
                partial.window().surface() == Direction.UP, "Surface height and direction");
        var empty = new TankRenderState(Direction.NORTH, Direction.UP, blank, 0, capacity, blank, false, false);
        helper.assertTrue(empty.displayedFluid().isBlank(), "Unlocked empty tank has no display");
        var locked = new TankRenderState(Direction.NORTH, Direction.UP, blank, 0, capacity, lava, false, false);
        helper.assertTrue(locked.displayedFluid().equals(lava) && locked.window().minY() == locked.window().maxY(),
                "Locked empty tank has the lock sprite but no fill height");
        var gas = new TankRenderState(Direction.DOWN, Direction.NORTH, water, capacity / 2,
                capacity, blank, true, false);
        helper.assertTrue(Math.abs(gas.window().minZ() - .16f) < .00001f &&
                Math.abs(gas.window().maxZ() - .5f) < .00001f && gas.window().surface() == Direction.NORTH,
                "Gas fills down from the opposite edge on a vertical tank");
        var creative = new TankRenderState(Direction.UP, Direction.NORTH, water, 1, capacity, blank, false, true);
        helper.assertTrue(creative.fill() == 1 && creative.window().surface() == Direction.NORTH, "Creative full");
        var huge = new TankRenderState(Direction.NORTH, Direction.UP, water, Long.MAX_VALUE, Long.MAX_VALUE,
                blank, false, false);
        helper.assertTrue(huge.fill() == 1 && huge.displayedAmount() == Long.MAX_VALUE / 81, "No overflow");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void boilerRelativeFireboxLayer(GameTestHelper helper) {
        var casing = Blocks.IRON_BLOCK.defaultBlockState();
        var idle = Blocks.NETHER_BRICKS.defaultBlockState();
        var active = Blocks.MAGMA_BLOCK.defaultBlockState();
        var states = new BoilerPartVisual(casing, idle, active);
        var pos = new BlockPos(15, 100, -22);
        var below = pos.offset(1, -1, 5);
        helper.assertTrue(states.stateFor(pos, below, Direction.DOWN, false) == idle, "Idle firebox layer");
        helper.assertTrue(states.stateFor(pos, below, Direction.DOWN, true) == active, "Working firebox layer");
        helper.assertTrue(states.stateFor(pos, below.below(), Direction.DOWN, true) == casing, "Only exactly one layer");
        helper.assertTrue(states.stateFor(pos, below, Direction.EAST, true) == active, "Relative down may lie on X");
        helper.assertTrue(states.stateFor(pos, below, Direction.WEST, true) == casing, "Opposite rotated layer excluded");
        helper.succeed();
    }
}
