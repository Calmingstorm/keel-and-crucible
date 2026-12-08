package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.fabric.render.BlockRenderSnapshot;
import com.gregtechceu.gtceu.fabric.render.ber.FluidAreaRenderState;
import com.gregtechceu.gtceu.fabric.render.ber.RotorHolderVisualState;
import com.gregtechceu.gtceu.fabric.render.ber.StockFluidAreaLayout;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Map;
import java.util.Set;

public final class FluidAreaRotorProjectionGameTest implements FabricGameTest {

    @GameTest(template = EMPTY_STRUCTURE)
    public void fluidAreaProjection(GameTestHelper helper) {
        var origin = new BlockPos(133, 64, -92);
        var offset = new BlockPos.MutableBlockPos(0, 3, 5);
        var water = FluidVariant.of(Fluids.WATER);
        var lava = FluidVariant.of(Fluids.LAVA);
        var blank = FluidVariant.blank();
        var stock = FluidAreaRenderState.PlaneStyle.STOCK;
        var fixed = FluidAreaRenderState.project(true, false, List.of(offset), Direction.NORTH, Direction.UP,
                false, List.of(), lava, water, stock);
        offset.set(0, 0, 0);
        helper.assertTrue(fixed.visible() && fixed.fluid().equals(lava) && fixed.faces().equals(List.of(Direction.UP)),
                "Fixed fluid should ignore recipe and idle state, with an empty face list defaulting to UP");
        helper.assertTrue(fixed.worldBounds(origin).orElseThrow().equals(new AABB(133, 66.875, -87, 134, 68, -86)),
                "Bounds must include the world origin, immutable offset and plane style translation");

        var left = FluidAreaRenderState.Face.LEFT;
        var active = FluidAreaRenderState.project(true, true, fixed.offsets(), Direction.NORTH, Direction.UP,
                true, List.of(left), blank, water, stock);
        helper.assertTrue(active.visible() && active.fluid().equals(water) && active.faces().equals(List.of(Direction.WEST)),
                "Recipe visibility, left/right flipping or the horizontal plane convention changed");
        helper.assertTrue(FluidAreaRenderState.Face.UP.planeDirection(Direction.UP, Direction.WEST, false) == Direction.EAST,
                "A vertical controller must map its configured up face to a horizontal plane");

        var idle = FluidAreaRenderState.project(true, false, fixed.offsets(), Direction.NORTH, Direction.UP,
                false, List.of(), blank, water, stock);
        var unformed = FluidAreaRenderState.project(false, true, fixed.offsets(), Direction.NORTH, Direction.UP,
                false, List.of(), lava, water, stock);
        var missingTrait = FluidAreaRenderState.project(true, true, Set.of(), Direction.NORTH, Direction.UP,
                false, List.of(), lava, water, stock);
        var noRecipeFluid = FluidAreaRenderState.project(true, true, fixed.offsets(), Direction.NORTH, Direction.UP,
                false, List.of(), blank, blank, stock);
        helper.assertTrue(idle.worldBounds(origin).isEmpty() && unformed.worldBounds(origin).isEmpty() &&
                missingTrait.worldBounds(origin).isEmpty() && noRecipeFluid.worldBounds(origin).isEmpty(),
                "Idle recipes, unformed areas, missing traits and fluidless recipes must not draw");
        var furnace = StockFluidAreaLayout.PRIMITIVE_BLAST_FURNACE.project(true, false, Direction.EAST, Direction.UP,
                false, blank);
        var bath = StockFluidAreaLayout.LARGE_CHEMICAL_BATH.offsets(Direction.NORTH, Direction.UP, false);
        var mixer = StockFluidAreaLayout.LARGE_MIXER.offsets(Direction.NORTH, Direction.UP, true);
        helper.assertTrue(furnace.fluid().equals(lava) && furnace.offsets().equals(Set.of(new BlockPos(-1, 0, 0))) &&
                bath.size() == 15 && bath.contains(new BlockPos(-1, 1, 5)) && mixer.size() == 8 &&
                mixer.contains(new BlockPos(1, 3, 2)) && !mixer.contains(new BlockPos(0, 3, 2)),
                "Stock furnace, bath or mixer footprint differs from the main traits");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void rotorHolderProjection(GameTestHelper helper) {
        var base = new BlockRenderSnapshot(Map.of("is_painted", "true"), 0x123456, 0, 0, Map.of(), null);
        var rotor = RotorHolderVisualState.project(true, true, 1, true);
        var snapshot = rotor.applyTo(base);
        helper.assertTrue(snapshot.paintColor() == base.paintColor() && snapshot.properties().equals(Map.of(
                "is_painted", "true", "is_formed", "true", "has_rotor", "true", "emissive_rotor", "true",
                "rotor_spinning", "true")), "Canonical rotor selectors or unrelated machine paint were lost");
        var idle = RotorHolderVisualState.project(true, true, 0, false);
        var unformed = RotorHolderVisualState.project(false, true, 1, true);
        var empty = RotorHolderVisualState.project(true, false, 1, true);
        helper.assertTrue(!idle.spinning() && !empty.emissive(), "Idle or no-rotor state was projected incorrectly");
        int argb = 0xff6590ba;
        var tinted = rotor.applyTo(snapshot, argb);
        helper.assertTrue(RotorHolderVisualState.tint(tinted, 2) == argb &&
                RotorHolderVisualState.tint(tinted, -103) == argb && RotorHolderVisualState.tint(tinted, 1) == -1 &&
                RotorHolderVisualState.tint(empty.applyTo(tinted, argb), 2) == -1,
                "Signed material tint must be isolated from paint and disappear with the installed rotor");
        var pos = new BlockPos(40, 80, -20);
        var frontEnvelope = new AABB(40 - 4.0 / 1024.0, 79, -21, 41, 82, -18);
        helper.assertTrue(rotor.worldBounds(pos, Direction.WEST).equals(frontEnvelope) &&
                unformed.worldBounds(pos, Direction.WEST).equals(new AABB(pos)) &&
                empty.worldBounds(pos, Direction.WEST).equals(frontEnvelope),
                "The formed holder's 3×3 ring is present even without a rotor");
        helper.succeed();
    }
}
