package com.gregtechceu.gtceu.api.fluids;

import com.gregtechceu.gtceu.api.data.chemical.material.properties.FluidProperty;
import com.gregtechceu.gtceu.api.fluids.attribute.FluidAttribute;

import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Mutable declaration builder. A material property retains only its immutable snapshot. */
public final class FluidBuilder {
    private boolean block;
    private boolean customStill;
    private boolean customFlowing;
    private boolean colorEnabled = true;
    private @Nullable FluidState state;
    private @Nullable String name;
    private @Nullable String translation;
    private @Nullable Integer temperature;
    private @Nullable Integer color;
    private @Nullable Integer density;
    private @Nullable Integer luminosity;
    private @Nullable Integer viscosity;
    private int burnTime;
    private final Set<FluidAttribute> attributes = new LinkedHashSet<>();

    public FluidBuilder block() { block = true; return this; }
    public FluidBuilder customStill() { return textures(true); }
    public FluidBuilder textures(boolean still) {
        customStill = still;
        return disableColor();
    }
    public FluidBuilder textures(boolean still, boolean flowing) {
        customFlowing = flowing;
        return textures(still);
    }
    public FluidBuilder state(FluidState state) { this.state = Objects.requireNonNull(state); return this; }
    public FluidBuilder name(String name) { this.name = Objects.requireNonNull(name); return this; }
    public FluidBuilder translation(String translation) { this.translation = Objects.requireNonNull(translation); return this; }
    public FluidBuilder temperature(int kelvin) {
        if (kelvin <= 0) throw new IllegalArgumentException("temperature must be > 0");
        temperature = kelvin;
        return this;
    }
    public FluidBuilder color(int rgb) {
        color = toARGB(rgb);
        return color == -1 ? disableColor() : this;
    }
    public FluidBuilder disableColor() { colorEnabled = false; return this; }
    public FluidBuilder density(int density) { this.density = density == -1 ? null : density; return this; }
    public FluidBuilder density(double density) {
        // Native conversion uses the density of air as the dividing line.
        return density(density > 0.001225 ? (int) (1000 * density) :
                density < 0.001225 ? (int) (-0.1 / density) : 0);
    }
    public FluidBuilder luminosity(int luminosity) {
        if (luminosity < 0 || luminosity >= 16) throw new IllegalArgumentException("luminosity must be in [0, 16)");
        this.luminosity = luminosity;
        return this;
    }
    public FluidBuilder viscosity(int viscosity) {
        if (viscosity < 0) throw new IllegalArgumentException("viscosity must be >= 0");
        this.viscosity = viscosity;
        return this;
    }
    public FluidBuilder viscosity(double poise) { return viscosity((int) (poise * 10000)); }
    public FluidBuilder burnTime(int ticks) { burnTime = ticks; return this; }
    public FluidBuilder attribute(FluidAttribute attribute) { attributes.add(Objects.requireNonNull(attribute)); return this; }
    public FluidBuilder attributes(FluidAttribute... attributes) {
        for (var attribute : attributes) attribute(attribute);
        return this;
    }

    static int toARGB(int rgb) { return (rgb >>> 24) == 0 ? rgb | 0xff000000 : rgb; }

    public Definition snapshot() {
        return new Definition(state, name, translation, temperature, color, density, luminosity, viscosity,
                burnTime, block, customStill, customFlowing, colorEnabled, List.copyOf(attributes));
    }

    /** Compatibility for single-phase callers. */
    public FluidProperty build(FluidProperty.Phase phase) {
        var property = new FluidProperty();
        property.enqueueRegistration(phase.key(), this);
        return property;
    }

    public record Definition(@Nullable FluidState state, @Nullable String name, @Nullable String translation,
                             @Nullable Integer temperature, @Nullable Integer color, @Nullable Integer density,
                             @Nullable Integer luminosity, @Nullable Integer viscosity, int burnTime, boolean block,
                             boolean customStill, boolean customFlowing, boolean colorEnabled,
                             List<FluidAttribute> attributes) {
        public Definition { attributes = List.copyOf(attributes); }
    }
}
