package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.fabric.render.ber.CentralMonitorProjection;
import com.gregtechceu.gtceu.fabric.render.ber.FusionRingProjection;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public final class MonitorFusionProjectionGameTest implements FabricGameTest {

    @GameTest(template = EMPTY_STRUCTURE)
    public void monitorProjection(GameTestHelper helper) {
        var origin = new BlockPos(20, 70, 20);
        var screen = new BlockPos.MutableBlockPos(23, 75, 20);
        var line = Component.literal("Power");
        var text = new CentralMonitorProjection.Text(0, List.of(line));
        var group = new CentralMonitorProjection.Group(List.of(new BlockPos(1, 1, 0), BlockPos.ZERO,
                new BlockPos(1, 0, 0)), List.of(text));
        var monitor = new CentralMonitorProjection(true, true, Direction.NORTH, 2, 4, List.of(screen), List.of(group));
        screen.set(0, 0, 0);
        line.append(" changed");

        helper.assertTrue(monitor.displaysContent() && monitor.renderBounds(origin).equals(new AABB(19, 69, 19,
                24, 76, 22)), "Monitor bounds must include actual display blocks and isolate mutable positions");
        helper.assertTrue(!new CentralMonitorProjection(true, false, Direction.NORTH, 2, 4, List.of(), List.of())
                .displaysContent() && !new CentralMonitorProjection(false, true, Direction.NORTH, 2, 4, List.of(),
                        List.of()).displaysContent(), "Idle and unformed monitors must not display modules");
        helper.assertTrue(group.relativeCells().getFirst().equals(BlockPos.ZERO) && text.scale() == 0.0001 &&
                text.lines().getFirst().getString().equals("Power"), "Module rows, scale or text snapshot changed");
        var texture = ResourceLocation.withDefaultNamespace("textures/block/stone.png");
        helper.assertTrue(new CentralMonitorProjection.Graphic(0, 0, 2, 2, texture).fits(group, BlockPos.ZERO) &&
                !new CentralMonitorProjection.Graphic(0, 0, 1, 2, texture).fits(group, BlockPos.ZERO),
                "Graphics clipping must use the occupied endpoint cell and exclusive integer boundaries");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void fusionProjection(GameTestHelper helper) {
        var ring = new FusionRingProjection(true, 0xff0246ff, -25, Direction.WEST, Direction.Axis.Z);
        helper.assertTrue(ring.ringCenter().equals(new Vec3(-6.5, 0.5, 0.5)) && ring.upAxis() == Direction.Axis.Z,
                "Fusion torus must center seven blocks behind its controller and preserve resolved roll axis");
        helper.assertTrue(ring.whiteness(0) == 0 && Math.abs(ring.whiteness(0.5f) - 0.02f) < 0.00001f &&
                new FusionRingProjection(true, ring.argb(), 100, ring.back(), ring.upAxis()).whiteness(0) == 1,
                "Fusion's 50-tick triangle-wave must run from white to recipe color to white");
        helper.assertTrue(FusionRingProjection.renderBounds(new BlockPos(20, 70, 30))
                .equals(new AABB(-12, 38, -2, 53, 103, 63)), "Fusion must retain main's 32-block bounds inflation");
        helper.succeed();
    }
}
