package com.gregtechceu.gtceu.fabric.render.ber;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.minecraft.core.Direction;

import java.util.Objects;

/** Immutable display input published after client sync. Quantum and super tanks share the same native renderer. */
public record TankRenderState(Direction front, Direction up, FluidVariant stored, long amount, long capacity,
                              FluidVariant locked, boolean gas, boolean creative) {

    public static final float MIN = .16f;
    public static final float MAX = .84f;

    public TankRenderState {
        Objects.requireNonNull(front);
        Objects.requireNonNull(up);
        Objects.requireNonNull(stored);
        Objects.requireNonNull(locked);
        if (front.getAxis() == up.getAxis()) throw new IllegalArgumentException("Tank front and up must be perpendicular");
        if (amount < 0 || capacity < 0) throw new IllegalArgumentException("Negative tank quantity");
    }

    public FluidVariant displayedFluid() {
        return stored.isBlank() ? locked : stored;
    }

    /** Fabric quantities are droplets; main labels the display with the raw amount in mB, without a unit. */
    public long displayedAmount() {
        // Divide by the conversion ratio directly, without overflowing the long-sized quantum tank capacity.
        return amount / (FluidConstants.BUCKET / 1_000);
    }

    public float fill() {
        return creative || amount >= capacity ? 1 : (float) amount / capacity;
    }

    public Window window() {
        float bottom = gas ? MIN + (1 - fill()) * (MAX - MIN) : MIN;
        float top = gas ? MAX : MIN + fill() * (MAX - MIN);
        return switch (front) {
            case UP -> new Window(MIN, MAX, bottom, top, gas ? Direction.SOUTH : Direction.NORTH);
            case DOWN -> new Window(MIN, MAX, 1 - top, 1 - bottom, gas ? Direction.NORTH : Direction.SOUTH);
            default -> new Window(bottom, top, MIN, MAX, gas ? Direction.DOWN : Direction.UP);
        };
    }

    /** Local unrolled fluid geometry: the window-facing quad and the exposed fluid surface. */
    public record Window(float minY, float maxY, float minZ, float maxZ, Direction surface) {}
}
