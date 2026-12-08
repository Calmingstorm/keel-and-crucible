package com.gregtechceu.gtceu.api.fluids;

import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/** Declaration options for one native material fluid. */
public final class FluidBuilder {

    public record Settings(FluidState state, int temperature, boolean customStill, @Nullable String translation,
                           int color, boolean colorEnabled, boolean hasFluidBlock, int burnTime) {}

    private FluidState state = FluidState.LIQUID;
    private int temperature = -1;
    private boolean customStill;
    private @Nullable String translation;
    private int color = 0xFFFFFFFF;
    private boolean colorEnabled = true;
    private boolean hasFluidBlock;
    private int burnTime;

    public FluidBuilder state(FluidState state) {
        this.state = Objects.requireNonNull(state);
        return this;
    }

    public FluidBuilder temperature(int temperature) {
        if (temperature <= 0) throw new IllegalArgumentException("temperature must be > 0");
        this.temperature = temperature;
        return this;
    }

    public FluidBuilder customStill() {
        customStill = true;
        return this;
    }

    public FluidBuilder block() {
        hasFluidBlock = true;
        return this;
    }

    public FluidBuilder burnTime(int burnTime) {
        if (burnTime < 0) throw new IllegalArgumentException("burnTime must be >= 0");
        this.burnTime = burnTime;
        return this;
    }

    public FluidBuilder translation(String translation) {
        this.translation = Objects.requireNonNull(translation);
        return this;
    }

    public FluidBuilder color(int color) {
        this.color = (color & 0xFF000000) == 0 ? 0xFF000000 | color : color;
        if (this.color == 0xFFFFFFFF) disableColor();
        return this;
    }

    public FluidBuilder disableColor() {
        colorEnabled = false;
        return this;
    }

    public Settings settings() {
        return new Settings(state, temperature, customStill, translation, color, colorEnabled, hasFluidBlock, burnTime);
    }
}
