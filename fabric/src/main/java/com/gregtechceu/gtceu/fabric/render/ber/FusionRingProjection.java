package com.gregtechceu.gtceu.fabric.render.ber;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Objects;

/** Synchronized view of the FusionReactorMachine inputs used by main's FusionRingRender. */
public record FusionRingProjection(boolean working, int argb, long offsetTimer, Direction back, Direction.Axis upAxis) {

    public static final int VIEW_DISTANCE = 64;
    public static final float FADEOUT = 60;

    public FusionRingProjection {
        Objects.requireNonNull(back, "back");
        Objects.requireNonNull(upAxis, "upAxis");
    }

    public interface Provider {

        FusionRingProjection fusionRingProjection();
    }

    public static AABB renderBounds(BlockPos controller) {
        return new AABB(controller).inflate(VIEW_DISTANCE / 2.0);
    }

    public Vec3 ringCenter() {
        return new Vec3(back.getStepX() * 7 + 0.5, back.getStepY() * 7 + 0.5, back.getStepZ() * 7 + 0.5);
    }

    public float whiteness(float partialTick) {
        return Math.abs(Math.abs(offsetTimer % 50) + partialTick - 25) / 25;
    }
}
